package vn.loc.identity;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.SecretBox;

/**
 * Codes that show somebody holds a phone number. No carrier is connected, so a code reaches nobody: with the demo
 * switched on, the API gives it out instead.
 */
@Service
class PhoneCodes {

    private static final Duration TTL = Duration.ofMinutes(5);
    private static final Duration PROOF_TTL = Duration.ofMinutes(30);
    private static final Duration RESEND_AFTER = Duration.ofMinutes(1);
    private static final int MAX_TRIES = 3;
    private static final Duration LOCK_TIME = Duration.ofMinutes(5);
    private static final int MAX_CODES = 5;
    private static final Duration CODES_WINDOW = Duration.ofMinutes(10);
    private static final Duration PAUSE = Duration.ofMinutes(15);

    enum Purpose {
        REGISTER, RESET_PIN
    }

    private enum Status {
        WAITING, LOCKED, VERIFIED, USED
    }

    record Sent(UUID id, long expiresInSeconds, long resendInSeconds) {
    }

    record Proof(String proof, long expiresInSeconds) {
    }

    record Owner(UUID codeId, String phone, boolean faceMatched) {
    }

    private record Code(String codeEncrypted, Status status, int failedCount, boolean over) {
    }

    private record Earlier(Status status, Instant createdAt, Instant changedAt) {
    }

    private final SecureRandom random = new SecureRandom();
    private final JdbcClient jdbc;
    private final SecretBox secrets;
    private final TransactionTemplate transaction;

    PhoneCodes(JdbcClient jdbc, SecretBox secrets, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.secrets = secrets;
        this.transaction = transaction;
    }

    /** Says nothing about whether the number has an account. */
    @Transactional
    public Sent send(String phone, Purpose purpose) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:phone, 1))").param("phone", phone).query(Object.class).optional();
        refuseTooMany(jdbc.sql("SELECT status, created_at, changed_at FROM phone_codes WHERE phone = :phone ORDER BY created_at DESC LIMIT :max")
                .param("phone", phone).param("max", MAX_CODES).query(Earlier.class).list());
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO phone_codes (id, phone, purpose, code_encrypted, expires_at)
                VALUES (:id, :phone, :purpose, :code, now() + make_interval(secs => :ttl))""")
                .param("id", id).param("phone", phone).param("purpose", purpose.name())
                .param("code", secrets.encrypt("%06d".formatted(random.nextInt(1_000_000)))).param("ttl", TTL.toSeconds()).update();
        return new Sent(id, TTL.toSeconds(), RESEND_AFTER.toSeconds());
    }

    Proof verify(UUID id, String typed) {
        String proof = Crypto.randomToken();
        // Throw only after commit: a rollback would forget the failed try.
        int triesLeft = transaction.execute(status -> check(id, typed, proof));
        if (triesLeft == 0) {
            throw new ApiException(HttpStatus.LOCKED, "code_locked", "Too many wrong tries",
                    Map.of("retryInSeconds", LOCK_TIME.toSeconds()));
        }
        if (triesLeft > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "wrong_code", "The code is not correct", Map.of("triesLeft", triesLeft));
        }
        return new Proof(proof, PROOF_TTL.toSeconds());
    }

    /** Whose number the proof stands for. */
    @Transactional(propagation = Propagation.SUPPORTS)
    public Owner owner(String proof, Purpose purpose) {
        return jdbc.sql("""
                SELECT id AS code_id, phone, face_matched FROM phone_codes
                WHERE proof_hash = :proof AND purpose = :purpose AND status = 'VERIFIED' AND expires_at > now()""")
                .param("proof", Crypto.sha256(proof)).param("purpose", purpose.name()).query(Owner.class).optional()
                .orElseThrow(PhoneCodes::expired);
    }

    /** A proof works once. When the caller fails, it can be used again. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Owner use(String proof, Purpose purpose) {
        Owner owner = owner(proof, purpose);
        if (jdbc.sql("UPDATE phone_codes SET status = 'USED', changed_at = now() WHERE id = :id AND status = 'VERIFIED'")
                .param("id", owner.codeId()).update() == 0) {
            throw expired();
        }
        return owner;
    }

    void faceMatched(UUID codeId) {
        jdbc.sql("UPDATE phone_codes SET face_matched = true WHERE id = :id").param("id", codeId).update();
    }

    /** Only for the demo, where nobody receives the message. */
    String read(UUID id) {
        return secrets.decrypt(jdbc.sql("SELECT code_encrypted FROM phone_codes WHERE id = :id AND status = 'WAITING'")
                .param("id", id).query(String.class).optional().orElseThrow(PhoneCodes::expired));
    }

    /** @return the tries that are left, or -1 when the code was right */
    private int check(UUID id, String typed, String proof) {
        Code code = jdbc.sql("SELECT code_encrypted, status, failed_count, expires_at <= now() AS over FROM phone_codes WHERE id = :id FOR UPDATE")
                .param("id", id).query(Code.class).optional().orElseThrow(PhoneCodes::expired);
        if (code.status() == Status.LOCKED) {
            return 0;
        }
        if (code.status() != Status.WAITING || code.over()) {
            throw expired();
        }
        if (Crypto.sameText(secrets.decrypt(code.codeEncrypted()), typed)) {
            jdbc.sql("""
                    UPDATE phone_codes SET status = 'VERIFIED', proof_hash = :proof, changed_at = now(),
                        expires_at = now() + make_interval(secs => :ttl) WHERE id = :id""")
                    .param("proof", Crypto.sha256(proof)).param("ttl", PROOF_TTL.toSeconds()).param("id", id).update();
            return -1;
        }
        int left = MAX_TRIES - code.failedCount() - 1;
        jdbc.sql("UPDATE phone_codes SET failed_count = failed_count + 1, status = :status, changed_at = now() WHERE id = :id")
                .param("status", (left == 0 ? Status.LOCKED : Status.WAITING).name()).param("id", id).update();
        return left;
    }

    /** @param earlier newest first */
    private static void refuseTooMany(List<Earlier> earlier) {
        if (earlier.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        Earlier last = earlier.getFirst();
        if (last.status() == Status.LOCKED) {
            refuseUntil(last.changedAt().plus(LOCK_TIME), now, "code_locked");
        }
        if (earlier.size() == MAX_CODES && earlier.getLast().createdAt().isAfter(last.createdAt().minus(CODES_WINDOW))) {
            refuseUntil(last.createdAt().plus(PAUSE), now, "too_many_codes");
        }
        if (last.status() == Status.WAITING) {
            refuseUntil(last.createdAt().plus(RESEND_AFTER), now, "code_too_soon");
        }
    }

    private static void refuseUntil(Instant until, Instant now, String code) {
        if (now.isBefore(until)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, code, "Ask for a new code later",
                    Map.of("retryInSeconds", Duration.between(now, until).toSeconds() + 1));
        }
    }

    private static ApiException expired() {
        return new ApiException(HttpStatus.GONE, "code_expired", "Ask for a new code");
    }
}
