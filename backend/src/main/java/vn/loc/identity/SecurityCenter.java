package vn.loc.identity;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.kyc.IdentityChecks;
import vn.loc.shared.ApiException;

/** What a signed-in customer can do about the PIN and the devices that are signed in. */
@Service
class SecurityCenter {

    record SessionView(UUID id, String device, boolean current, Instant lastUsedAt) {
    }

    private final SessionRepository sessions;
    private final CredentialRepository credentials;
    private final PinVerifier pins;
    private final IdentityChecks identity;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transaction;

    SecurityCenter(SessionRepository sessions, CredentialRepository credentials, PinVerifier pins, IdentityChecks identity, PasswordEncoder encoder,
            TransactionTemplate transaction) {
        this.sessions = sessions;
        this.credentials = credentials;
        this.pins = pins;
        this.identity = identity;
        this.encoder = encoder;
        this.transaction = transaction;
    }

    /** The app renews its token while it is used, so the newest token tells when that was. */
    @Transactional(readOnly = true)
    List<SessionView> sessions(UUID userId, UUID current) {
        return sessions.active(userId, Instant.now()).stream().map(session -> new SessionView(session.familyId(),
                session.device().name(), session.familyId().equals(current), session.createdAt())).toList();
    }

    @Transactional
    void end(UUID userId, UUID sessionId) {
        if (sessions.revokeFamilyOf(userId, sessionId, Instant.now()) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "session_not_found", "No open session has this id");
        }
    }

    @Transactional
    void endOthers(UUID userId, UUID current) {
        sessions.revokeOthers(userId, current, Instant.now());
    }

    /** Whoever knew the old PIN may be signed in somewhere, so every other session ends. */
    void changePin(UUID userId, UUID current, String pin, String newPin) {
        pins.verifyForChange(userId, pin);
        if (pin.equals(newPin)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "pin_unchanged", "The new PIN is the old one");
        }
        PinRules.check(newPin, identity.birthDateOf(userId).orElse(null));
        String hash = encoder.encode(newPin);
        transaction.executeWithoutResult(status -> {
            credentials.findForUpdate(userId).orElseThrow().change(hash);
            sessions.revokeOthers(userId, current, Instant.now());
        });
    }
}
