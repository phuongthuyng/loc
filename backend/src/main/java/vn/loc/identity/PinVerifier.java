package vn.loc.identity;

import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.shared.ApiException;

/** Checks a PIN and locks it for 15 minutes after five wrong tries. */
@Service
public class PinVerifier {

    private enum Result {
        OK, WRONG, LOCKED
    }

    private final CredentialRepository credentials;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transaction;

    PinVerifier(CredentialRepository credentials, PasswordEncoder encoder, TransactionTemplate transaction) {
        this.credentials = credentials;
        this.encoder = encoder;
        this.transaction = transaction;
    }

    public void verify(UUID userId, String pin) {
        // Throw only after commit: a rollback would forget the failed try.
        switch (transaction.execute(status -> check(userId, pin))) {
            case WRONG -> throw new ApiException(HttpStatus.UNAUTHORIZED, "WRONG_PIN", "The PIN is not correct");
            case LOCKED -> throw new ApiException(HttpStatus.LOCKED, "PIN_LOCKED", "Too many wrong tries, wait 15 minutes");
            case OK -> { }
        }
    }

    private Result check(UUID userId, String pin) {
        Credential credential = credentials.findForUpdate(userId).orElseThrow();
        Instant now = Instant.now();
        if (credential.isLocked(now)) {
            return Result.LOCKED;
        }
        if (encoder.matches(pin, credential.pinHash())) {
            credential.recordSuccess();
            return Result.OK;
        }
        credential.recordFailure(now);
        return credential.isLocked(now) ? Result.LOCKED : Result.WRONG;
    }
}
