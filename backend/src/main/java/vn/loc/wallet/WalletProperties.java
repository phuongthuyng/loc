package vn.loc.wallet;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param answerTimeout how long the other bank may take before it is asked again */
@Validated
@ConfigurationProperties("loc.wallet")
record WalletProperties(@NotNull Duration answerTimeout) {
}
