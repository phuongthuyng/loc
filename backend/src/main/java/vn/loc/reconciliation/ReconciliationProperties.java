package vn.loc.reconciliation;

import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param startTime when yesterday's statement is ready, in Vietnam
 * @param sameDay   allows a run for a day that is not over, for trying the product
 */
@Validated
@ConfigurationProperties("loc.reconciliation")
record ReconciliationProperties(@NotNull LocalTime startTime, boolean sameDay) {
}
