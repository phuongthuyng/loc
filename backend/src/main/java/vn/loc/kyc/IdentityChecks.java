package vn.loc.kyc;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.kyc.IdentityCheck.Photo;
import vn.loc.kyc.IdentityCheck.Reason;
import vn.loc.kyc.IdentityCheck.Status;
import vn.loc.kyc.IdentityCheck.Submission;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Names;
import vn.loc.shared.SecretBox;
import vn.loc.shared.Vietnam;
import vn.loc.staff.AuditLog;
import vn.loc.staff.Staff;

/** Checks the citizen card and the face of a customer. What the provider is not sure about, an employee decides. */
@Service
public class IdentityChecks {

    static final int SURE_FROM = 90;
    private static final int EXPIRING_DAYS = 30;
    private static final String TARGET = "IDENTITY_CHECK";

    record Line(UUID id, String fullName, Reason reason, OffsetDateTime createdAt) {
    }

    /** @param accountsOnDevice how many customers were checked on this device, 0 when it is not known */
    record Case(IdentityCheck check, String phone, UUID userId, Integer faceScore, int sureFrom, boolean watchlisted, int accountsOnDevice,
            List<Photo> photos) {
    }

    private record Row(UUID id, String reference, String phone, UUID userId, Status status, Reason reason, String fullName, LocalDate birthDate,
            String address, String cardNoEncrypted, LocalDate cardExpiresOn, Integer faceScore, boolean watchlisted, UUID deviceId,
            String note, OffsetDateTime createdAt) {
    }

    private final JdbcClient jdbc;
    private final IdentityProvider provider;
    private final SecretBox secrets;
    private final AuditLog audit;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transaction;

    IdentityChecks(JdbcClient jdbc, IdentityProvider provider, SecretBox secrets, AuditLog audit, ApplicationEventPublisher events,
            TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.provider = provider;
        this.secrets = secrets;
        this.audit = audit;
        this.events = events;
        this.transaction = transaction;
    }

    /**
     * @param userId null while there is no account yet
     * @param knownAs the name of the account, which the card has to confirm; null while there is no account yet
     */
    public IdentityCheck submit(String phone, UUID userId, String knownAs, Submission photos) {
        ChipCard card = ChipCard.parse(photos.card());
        LocalDate expiresOn = card.expiresOn();
        if (expiresOn != null && !expiresOn.isAfter(Vietnam.today())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "card_expired", "The card was valid until " + expiresOn);
        }
        var result = provider.check(card.number(), photos.front(), photos.back(), photos.face());
        return transaction.execute(status -> save(phone, userId, knownAs, photos, card, result));
    }

    public Optional<IdentityCheck> latestWithoutAccount(String phone) {
        return latest("phone = :key AND user_id IS NULL", phone);
    }

    public Optional<IdentityCheck> latestOf(UUID userId) {
        return latest("user_id = :key", userId);
    }

    /** Gives the check to the account that is being opened. Returns the name on the card. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String claim(UUID checkId, String phone, UUID userId) {
        return jdbc.sql("""
                UPDATE identity_checks SET user_id = :user
                WHERE id = :id AND phone = :phone AND user_id IS NULL AND status = 'APPROVED' AND NOT EXISTS (
                    SELECT 1 FROM identity_checks other WHERE other.card_no_hash = identity_checks.card_no_hash
                        AND other.user_id IS NOT NULL AND other.status = 'APPROVED') RETURNING full_name""")
                .param("user", userId).param("id", checkId).param("phone", phone).query(String.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "identity_not_approved", "This check does not open an account"));
    }

    /** Empty when the customer never showed a card, so there is nothing to compare with. */
    public Optional<Boolean> isFaceOf(UUID userId, String face) {
        return approved(userId).map(row -> provider.compare(secrets.decrypt(row.cardNoEncrypted()), photo(row.id(), Photo.FACE), face) >= SURE_FROM);
    }

    /** Empty when the customer has not shown a card that was accepted. */
    public Optional<String> cardNumberOf(UUID userId) {
        return approved(userId).map(row -> secrets.decrypt(row.cardNoEncrypted()));
    }

    public Optional<LocalDate> birthDateOf(UUID userId) {
        return approved(userId).map(Row::birthDate);
    }

    /** Stands in for the employee when somebody tries the product. */
    @Transactional
    public void approveDemo(UUID checkId) {
        Row row = waiting(checkId);
        audit.bySystem("IDENTITY_APPROVED", TARGET, checkId, "Demo", null, null);
        decide(row, Status.APPROVED, row.reason(), null, null);
    }

    List<Line> waiting(int limit) {
        return jdbc.sql("SELECT id, full_name, reason, created_at FROM identity_checks WHERE status = 'IN_REVIEW' ORDER BY created_at LIMIT :limit")
                .param("limit", limit).query(Line.class).list();
    }

    Case caseOf(UUID id) {
        Row row = row("id = :key", id, "").orElseThrow(IdentityChecks::notFound);
        int onDevice = row.deviceId() == null ? 0 : jdbc.sql("SELECT count(DISTINCT phone) FROM identity_checks WHERE device_id = :device")
                .param("device", row.deviceId()).query(Integer.class).single();
        return new Case(view(row), row.phone(), row.userId(), row.faceScore(), SURE_FROM, row.watchlisted(), onDevice,
                jdbc.sql("SELECT kind FROM identity_photos WHERE check_id = :id").param("id", id).query(Photo.class).list());
    }

    /** Every look at a photo is logged. */
    @Transactional
    public String openPhoto(Staff staff, UUID id, Photo kind) {
        String photo = photo(id, kind);
        audit.byStaff(staff, "IDENTITY_PHOTO_VIEWED", TARGET, id, null, null, Map.of("photo", kind));
        return photo;
    }

    @Transactional
    public void decide(Staff staff, UUID id, Status to, String note) {
        Row row = waiting(id);
        audit.byStaff(staff, "IDENTITY_" + to, TARGET, id, note, Map.of("status", row.status()), Map.of("status", to));
        decide(row, to, row.reason(), note, staff.id());
    }

    /** The customer has to show the card and the face again. */
    @Transactional
    public void askAgain(Staff staff, UUID userId, String note) {
        String phone = jdbc.sql("SELECT phone FROM users WHERE id = :id").param("id", userId).query(String.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "customer_not_found", "No customer has this id"));
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO identity_checks (id, reference, phone, user_id, status, reason, note, decided_at, decided_by)
                VALUES (:id, :reference, :phone, :user, 'RETAKE', 'ASKED_AGAIN', :note, now(), :staff)""")
                .param("id", id).param("reference", Crypto.newReference("HS")).param("phone", phone).param("user", userId)
                .param("note", note).param("staff", staff.id()).update();
        audit.byStaff(staff, "IDENTITY_ASKED_AGAIN", "CUSTOMER", userId, note, null, null);
        events.publishEvent(new IdentityDecided(userId, id, Status.RETAKE, null));
    }

    private IdentityCheck save(String phone, UUID userId, String knownAs, Submission photos, ChipCard card, IdentityProvider.Result result) {
        String hash = secrets.fingerprint(card.number());
        // Two people who show the same card at once must not both pass.
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:hash, 0))").param("hash", hash).query(Object.class).optional();
        UUID id = UUID.randomUUID();
        Reason reason = reason(userId, knownAs, card, result, hash);
        Status status = reason == null ? Status.APPROVED : reason == Reason.CARD_UNREADABLE ? Status.RETAKE : Status.IN_REVIEW;
        jdbc.sql("""
                INSERT INTO identity_checks (id, reference, phone, user_id, status, reason, full_name, birth_date, address, card_no_encrypted,
                    card_no_hash, card_expires_on, face_score, watchlisted, device_id)
                VALUES (:id, :reference, :phone, :user, :status, :reason, :name, :birth, :address, :card, :hash, :expires, :score, :listed, :device)""")
                .param("id", id).param("reference", Crypto.newReference("HS")).param("phone", phone).param("user", userId)
                .param("status", status.name()).param("reason", reason == null ? null : reason.name()).param("name", card.fullName())
                .param("birth", card.birthDate()).param("address", card.address()).param("card", secrets.encrypt(card.number()))
                .param("hash", hash).param("expires", card.expiresOn()).param("score", result.faceScore())
                .param("listed", result.watchlisted()).param("device", photos.deviceId()).update();
        if (status != Status.RETAKE) {
            Map.of(Photo.FRONT, photos.front(), Photo.BACK, photos.back(), Photo.FACE, photos.face()).forEach((kind, content) ->
                    jdbc.sql("INSERT INTO identity_photos (check_id, kind, content_encrypted) VALUES (:id, :kind, :content)")
                            .param("id", id).param("kind", kind.name()).param("content", secrets.encrypt(content)).update());
        }
        if (userId != null) {
            events.publishEvent(new IdentityDecided(userId, id, status, status == Status.APPROVED ? card.fullName() : null));
        }
        return latest("id = :key", id).orElseThrow();
    }

    private Reason reason(UUID userId, String knownAs, ChipCard card, IdentityProvider.Result result, String hash) {
        if (!result.readable()) {
            return Reason.CARD_UNREADABLE;
        }
        if (result.watchlisted()) {
            return Reason.WATCHLISTED;
        }
        boolean inUse = jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM identity_checks WHERE card_no_hash = :hash AND status = 'APPROVED' AND user_id IS NOT NULL
                    AND user_id IS DISTINCT FROM :user)""").param("hash", hash).param("user", userId).query(Boolean.class).single();
        if (inUse) {
            return Reason.CARD_IN_USE;
        }
        if (result.faceScore() < SURE_FROM) {
            return Reason.FACE_UNSURE;
        }
        if (knownAs != null && !Names.same(knownAs, card.fullName())) {
            return Reason.NAME_DIFFERS;
        }
        LocalDate expiresOn = card.expiresOn();
        return expiresOn != null && expiresOn.isBefore(Vietnam.today().plusDays(EXPIRING_DAYS)) ? Reason.CARD_EXPIRING : null;
    }

    private void decide(Row row, Status to, Reason reason, String note, UUID staffId) {
        jdbc.sql("UPDATE identity_checks SET status = :status, reason = :reason, note = :note, decided_at = now(), decided_by = :staff WHERE id = :id")
                .param("status", to.name()).param("reason", to == Status.APPROVED ? null : reason.name()).param("note", note)
                .param("staff", staffId).param("id", row.id()).update();
        if (row.userId() != null) {
            events.publishEvent(new IdentityDecided(row.userId(), row.id(), to, to == Status.APPROVED ? row.fullName() : null));
        }
    }

    private Row waiting(UUID id) {
        Row row = row("id = :key", id, "FOR UPDATE").orElseThrow(IdentityChecks::notFound);
        if (row.status() != Status.IN_REVIEW) {
            throw new ApiException(HttpStatus.CONFLICT, "identity_check_decided", "The check is " + row.status());
        }
        return row;
    }

    private Optional<Row> approved(UUID userId) {
        return row("user_id = :key AND status = 'APPROVED'", userId, "");
    }

    private String photo(UUID id, Photo kind) {
        return secrets.decrypt(jdbc.sql("SELECT content_encrypted FROM identity_photos WHERE check_id = :id AND kind = :kind")
                .param("id", id).param("kind", kind.name()).query(String.class).optional().orElseThrow(IdentityChecks::notFound));
    }

    private Optional<IdentityCheck> latest(String condition, Object key) {
        return row(condition, key, "").map(this::view);
    }

    private Optional<Row> row(String condition, Object key, String lock) {
        return jdbc.sql("""
                SELECT id, reference, phone, user_id, status, reason, full_name, birth_date, address, card_no_encrypted, card_expires_on,
                    face_score, watchlisted, device_id, note, created_at
                FROM identity_checks WHERE %s ORDER BY created_at DESC LIMIT 1 %s""".formatted(condition, lock))
                .param("key", key).query(Row.class).optional();
    }

    private IdentityCheck view(Row row) {
        return new IdentityCheck(row.id(), row.reference(), row.status(), row.reason(), row.fullName(), row.birthDate(),
                row.cardNoEncrypted() == null ? null : ChipCard.mask(secrets.decrypt(row.cardNoEncrypted())), row.address(),
                row.cardExpiresOn(), row.note(), row.status() == Status.IN_REVIEW ? answerBy(row.createdAt()) : null, row.createdAt());
    }

    /** By 17:00 for what came in before 15:00, otherwise by 11:00 on the next working day. */
    static OffsetDateTime answerBy(OffsetDateTime createdAt) {
        ZonedDateTime sent = createdAt.atZoneSameInstant(Vietnam.ZONE);
        boolean sameDay = sent.getHour() < 15 && sent.getDayOfWeek() != DayOfWeek.SUNDAY;
        LocalDate day = sameDay ? sent.toLocalDate() : sent.toLocalDate().plusDays(1);
        if (day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            day = day.plusDays(1);
        }
        return day.atTime(LocalTime.of(sameDay ? 17 : 11, 0)).atZone(Vietnam.ZONE).toOffsetDateTime();
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "identity_check_not_found", "No identity check has this id");
    }
}
