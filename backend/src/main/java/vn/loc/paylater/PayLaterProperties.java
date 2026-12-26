package vn.loc.paylater;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param creditBureauUrl where the credit history of a customer is kept
 * @param minMonths       how long somebody must have used the account, with income in each month
 */
@Validated
@ConfigurationProperties("loc.pay-later")
record PayLaterProperties(@NotNull String creditBureauUrl, @Min(0) int minMonths) {
}
