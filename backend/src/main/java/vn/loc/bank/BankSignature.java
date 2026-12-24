package vn.loc.bank;

import java.time.Duration;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;

/** Proves that a message comes from the partner bank, which also runs the card network, and is not an old one. */
@Component
public class BankSignature {

    private static final Duration MAX_CLOCK_DIFFERENCE = Duration.ofMinutes(5);

    private final BankProperties properties;

    BankSignature(BankProperties properties) {
        this.properties = properties;
    }

    public void verify(long timestamp, String signature, String body) {
        Duration difference = Duration.between(Instant.ofEpochSecond(timestamp), Instant.now()).abs();
        if (!Crypto.sameText(Crypto.sign(properties.callbackSecret(), timestamp, body), signature)
                || difference.compareTo(MAX_CLOCK_DIFFERENCE) > 0) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_signature", "The signature is wrong or too old");
        }
    }
}
