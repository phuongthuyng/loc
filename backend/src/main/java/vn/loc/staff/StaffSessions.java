package vn.loc.staff;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.SecretBox;

/**
 * Sign-in for employees, with a password and a code from their phone. The token is looked up on every request, so a
 * change of role or a lock works at once.
 */
@Service
class StaffSessions {

    static final String START = "loc_staff_";
    private static final int MAX_FAILURES = 5;

    record Token(String accessToken, OffsetDateTime expiresAt, Staff staff) {
    }

    private record Account(UUID id, String email, String fullName, StaffRole role, String passwordHash,
            String totpSecretEncrypted, long totpLastStep, int failedCount, OffsetDateTime lockedUntil) {

        Staff staff() {
            return new Staff(id, email, fullName, role);
        }
    }

    private enum Failure {
        WRONG, LOCKED
    }

    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    private final SecretBox secrets;
    private final AuditLog audit;
    private final StaffProperties properties;
    private final TransactionTemplate transaction;
    private final String unusedHash;

    StaffSessions(JdbcClient jdbc, PasswordEncoder encoder, SecretBox secrets, AuditLog audit, StaffProperties properties,
            TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.secrets = secrets;
        this.audit = audit;
        this.properties = properties;
        this.transaction = transaction;
        this.unusedHash = encoder.encode("unused");
    }

    Token signIn(String email, String password, String code) {
        // Throw only after commit: a rollback would forget the failed try.
        var failure = new AtomicReference<Failure>();
        Token token = transaction.execute(status -> {
            Account account = findForUpdate(email.toLowerCase(Locale.ROOT)).orElse(null);
            failure.set(check(account, password, code));
            return failure.get() == null ? open(account.staff()) : null;
        });
        if (failure.get() == Failure.LOCKED) {
            throw new ApiException(HttpStatus.LOCKED, "sign_in_locked", "Too many wrong tries, wait 15 minutes");
        }
        if (failure.get() == Failure.WRONG) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "wrong_credentials", "The email, password or code is not correct");
        }
        return token;
    }

    /** Never says which of the three was wrong. */
    private Failure check(Account account, String password, String code) {
        if (account == null) {
            encoder.matches(password, unusedHash);
            return Failure.WRONG;
        }
        if (account.lockedUntil() != null && account.lockedUntil().isAfter(OffsetDateTime.now())) {
            return Failure.LOCKED;
        }
        OptionalLong step = Totp.accept(secrets.decrypt(account.totpSecretEncrypted()), code, Instant.now(), account.totpLastStep());
        if (encoder.matches(password, account.passwordHash()) && step.isPresent()) {
            jdbc.sql("""
                    UPDATE staff_users SET failed_count = 0, locked_until = NULL, totp_last_step = :step, last_sign_in_at = now()
                    WHERE id = :id""").param("step", step.getAsLong()).param("id", account.id()).update();
            audit.byStaff(account.staff(), "SIGNED_IN", "STAFF", account.id(), null, null, null);
            return null;
        }
        boolean lock = account.failedCount() + 1 >= MAX_FAILURES;
        jdbc.sql("""
                UPDATE staff_users SET failed_count = CASE WHEN :lock THEN 0 ELSE failed_count + 1 END,
                    locked_until = CASE WHEN :lock THEN now() + interval '15 minutes' END
                WHERE id = :id""").param("lock", lock).param("id", account.id()).update();
        audit.byStaff(account.staff(), "SIGN_IN_FAILED", "STAFF", account.id(), null, null, null);
        return lock ? Failure.LOCKED : Failure.WRONG;
    }

    private Token open(Staff staff) {
        String token = START + Crypto.randomToken();
        OffsetDateTime expiresAt = OffsetDateTime.now().plus(properties.sessionTtl());
        jdbc.sql("""
                INSERT INTO staff_sessions (id, staff_user_id, token_hash, ip, expires_at)
                VALUES (:id, :staff, :hash, :ip, :expires)""")
                .param("id", UUID.randomUUID()).param("staff", staff.id()).param("hash", Crypto.sha256(token))
                .param("ip", AuditLog.clientIp()).param("expires", expiresAt).update();
        return new Token(token, expiresAt, staff);
    }

    Staff authenticate(String token) {
        return jdbc.sql("""
                UPDATE staff_sessions s SET last_seen_at = now() FROM staff_users u
                WHERE u.id = s.staff_user_id AND u.status = 'ACTIVE' AND s.token_hash = :hash AND s.revoked_at IS NULL
                    AND s.expires_at > now() AND s.last_seen_at > now() - :idle * interval '1 millisecond'
                RETURNING u.id, u.email, u.full_name, u.role""")
                .param("hash", Crypto.sha256(token)).param("idle", properties.idleTimeout().toMillis())
                .query(Staff.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "session_ended", "Sign in again"));
    }

    void signOut(String token) {
        jdbc.sql("UPDATE staff_sessions SET revoked_at = now() WHERE token_hash = :hash AND revoked_at IS NULL")
                .param("hash", Crypto.sha256(token)).update();
    }

    void revokeAll(UUID staffId) {
        jdbc.sql("UPDATE staff_sessions SET revoked_at = now() WHERE staff_user_id = :staff AND revoked_at IS NULL")
                .param("staff", staffId).update();
    }

    private Optional<Account> findForUpdate(String email) {
        return jdbc.sql("""
                SELECT id, email, full_name, role, password_hash, totp_secret_encrypted, totp_last_step, failed_count, locked_until
                FROM staff_users WHERE email = :email AND status = 'ACTIVE' FOR UPDATE""")
                .param("email", email).query(Account.class).optional();
    }
}
