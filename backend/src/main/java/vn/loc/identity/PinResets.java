package vn.loc.identity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.identity.PhoneCodes.Purpose;
import vn.loc.kyc.IdentityChecks;
import vn.loc.shared.ApiException;

/** A new PIN for a customer who forgot it: the phone number and the face have to be theirs. */
@Service
class PinResets {

    private final PhoneCodes codes;
    private final UserRepository users;
    private final CredentialRepository credentials;
    private final SessionRepository sessions;
    private final IdentityChecks identity;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transaction;

    PinResets(PhoneCodes codes, UserRepository users, CredentialRepository credentials, SessionRepository sessions, IdentityChecks identity,
            PasswordEncoder encoder, TransactionTemplate transaction) {
        this.codes = codes;
        this.users = users;
        this.credentials = credentials;
        this.sessions = sessions;
        this.identity = identity;
        this.encoder = encoder;
        this.transaction = transaction;
    }

    void compareFace(String proof, String face) {
        var owner = codes.owner(proof, Purpose.RESET_PIN);
        boolean same = identity.isFaceOf(userOf(owner.phone()), face).orElseThrow(() ->
                new ApiException(HttpStatus.CONFLICT, "identity_missing", "There is no photo of this customer to compare with"));
        if (!same) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "face_differs", "This is not the face of the customer");
        }
        codes.faceMatched(owner.codeId());
    }

    /** Ends every session, because the old PIN may have been used by somebody else. */
    void reset(String proof, String newPin) {
        UUID userId = userOf(codes.owner(proof, Purpose.RESET_PIN).phone());
        PinRules.check(newPin, identity.birthDateOf(userId).orElse(null));
        String hash = encoder.encode(newPin);
        transaction.executeWithoutResult(status -> {
            if (!codes.use(proof, Purpose.RESET_PIN).faceMatched()) {
                throw new ApiException(HttpStatus.CONFLICT, "face_missing", "Compare the face first");
            }
            Credential credential = credentials.findForUpdate(userId).orElseThrow();
            credential.change(hash);
            credential.recordSuccess();
            sessions.revokeAll(userId, Instant.now());
        });
    }

    private UUID userOf(String phone) {
        return users.findByPhone(phone).filter(User::isActive).map(User::id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "account_not_found", "This number has no account"));
    }
}
