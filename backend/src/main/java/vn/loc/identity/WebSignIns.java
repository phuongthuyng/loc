package vn.loc.identity;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;

/** Lets a browser in without typing the PIN there: the customer says yes in the app. */
@Service
class WebSignIns {

    private static final Duration TTL = Duration.ofMinutes(2);
    /** More requests than this in ten minutes are not shown, so that nobody can wear a customer down with them. */
    private static final int MAX_SHOWN = 5;

    enum Status {
        WAITING, APPROVED, DECLINED, USED
    }

    record Started(UUID id, String secret, long expiresInSeconds) {
    }

    record View(UUID id, String browser, String ipAddress, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
    }

    private record Request(UUID userId, String secretHash, String browser, String ipAddress, Status status, boolean over) {
    }

    private final JdbcClient jdbc;
    private final UserRepository users;
    private final AuthService auth;
    private final ApplicationEventPublisher events;

    WebSignIns(JdbcClient jdbc, UserRepository users, AuthService auth, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.users = users;
        this.auth = auth;
        this.events = events;
    }

    /**
     * An unknown number gets the same answer as a known one, so nobody can probe which numbers exist.
     *
     * @param phone null when the browser shows a QR code instead
     */
    @Transactional
    public Started start(String phone, String browser, String ip) {
        UUID id = UUID.randomUUID();
        String secret = Crypto.randomToken();
        UUID userId = phone == null ? null : users.findByPhone(phone).filter(User::isActive).map(User::id).orElse(null);
        jdbc.sql("""
                INSERT INTO web_sign_ins (id, user_id, secret_hash, browser, ip_address, status, expires_at)
                VALUES (:id, :user, :hash, :browser, :ip, 'WAITING', now() + make_interval(secs => :ttl))""")
                .param("id", id).param("user", userId).param("hash", Crypto.sha256(secret)).param("browser", browser)
                .param("ip", ip).param("ttl", TTL.toSeconds()).update();
        if (userId != null && recent(userId) <= MAX_SHOWN) {
            events.publishEvent(new WebSignInRequested(userId, id, browser));
        }
        return new Started(id, secret, TTL.toSeconds());
    }

    /** Empty while the customer has not answered. The secret stays in the browser that asked. */
    @Transactional
    public Optional<AuthService.Tokens> finish(UUID id, String secret) {
        Request request = lock(id);
        if (!Crypto.sameText(request.secretHash(), Crypto.sha256(secret))) {
            throw notFound();
        }
        if (request.status() == Status.DECLINED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "sign_in_declined", "The customer said no");
        }
        if (request.status() == Status.USED || request.over()) {
            throw new ApiException(HttpStatus.GONE, "sign_in_expired", "Nobody answered in time");
        }
        if (request.status() == Status.WAITING) {
            return Optional.empty();
        }
        setStatus(id, Status.USED);
        return Optional.of(auth.openApproved(request.userId(), new Device(null, request.browser()), request.ipAddress()));
    }

    List<View> waiting(UUID userId) {
        if (recent(userId) > MAX_SHOWN) {
            return List.of();
        }
        return jdbc.sql("""
                SELECT id, browser, ip_address, created_at, expires_at FROM web_sign_ins
                WHERE user_id = :user AND status = 'WAITING' AND expires_at > now() ORDER BY created_at DESC""")
                .param("user", userId).query(View.class).list();
    }

    /** A code that was scanned belongs to nobody yet. */
    View get(UUID userId, UUID id) {
        return jdbc.sql("""
                SELECT id, browser, ip_address, created_at, expires_at FROM web_sign_ins
                WHERE id = :id AND (user_id IS NULL OR user_id = :user) AND status = 'WAITING' AND expires_at > now()""")
                .param("id", id).param("user", userId).query(View.class).optional().orElseThrow(WebSignIns::notFound);
    }

    @Transactional
    public void answer(UUID userId, UUID id, boolean yes) {
        Request request = lock(id);
        if (request.userId() != null && !request.userId().equals(userId)) {
            throw notFound();
        }
        if (request.status() != Status.WAITING || request.over()) {
            throw new ApiException(HttpStatus.GONE, "sign_in_expired", "This request is over");
        }
        jdbc.sql("UPDATE web_sign_ins SET user_id = :user WHERE id = :id").param("user", userId).param("id", id).update();
        setStatus(id, yes ? Status.APPROVED : Status.DECLINED);
    }

    private int recent(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM web_sign_ins WHERE user_id = :user AND created_at > now() - interval '10 minutes' AND status <> 'USED'")
                .param("user", userId).query(Integer.class).single();
    }

    private Request lock(UUID id) {
        return jdbc.sql("""
                SELECT user_id, secret_hash, browser, ip_address, status, expires_at <= now() AS over FROM web_sign_ins
                WHERE id = :id FOR UPDATE""").param("id", id).query(Request.class).optional().orElseThrow(WebSignIns::notFound);
    }

    private void setStatus(UUID id, Status status) {
        jdbc.sql("UPDATE web_sign_ins SET status = :status WHERE id = :id").param("status", status.name()).param("id", id).update();
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "sign_in_not_found", "No request to sign in has this id");
    }
}
