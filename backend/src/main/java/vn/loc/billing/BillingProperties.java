package vn.loc.billing;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param baseUrl       where companies are asked for their bills
 * @param answerTimeout how long a payment may take before the bank is asked again
 */
@Validated
@ConfigurationProperties("loc.billing")
record BillingProperties(@NotNull String baseUrl, @NotNull Duration answerTimeout) {
}
