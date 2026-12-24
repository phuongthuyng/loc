package vn.loc.bank;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param giveUpAfter when automatic checks stop and reconciliation takes over; held money stays on hold
 */
@Validated
@ConfigurationProperties("loc.bank")
record BankProperties(
        @NotNull URI baseUrl, @NotNull @Size(min = 32) String callbackSecret,
        @NotNull Duration connectTimeout, @NotNull Duration readTimeout,
        @NotNull Duration firstCheckDelay, @NotNull Duration maxCheckDelay, @NotNull Duration giveUpAfter) {
}
