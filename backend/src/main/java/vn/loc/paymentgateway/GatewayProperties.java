package vn.loc.paymentgateway;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param answerTimeout   how long a payment or refund waits for the bank before the bank is asked
 * @param dataKey         encrypts webhook secrets in the database
 * @param webhookDelays   the pause before each try; their number is the number of tries
 * @param privateWebhooks allows webhook addresses inside the private network, for local use only
 */
@Validated
@ConfigurationProperties("loc.gateway")
record GatewayProperties(
        @NotNull URI checkoutUrl, @NotNull BigDecimal feeRate, @NotNull Duration paymentTtl, @NotNull Duration apiKeyTtl,
        @NotNull Duration answerTimeout, @NotNull @Size(min = 32) String dataKey,
        @NotNull @Size(min = 1) List<Duration> webhookDelays, @NotNull Duration webhookTimeout,
        @NotNull Duration webhookDisableAfter, @NotNull Duration webhookKeepFor, boolean privateWebhooks) {
}
