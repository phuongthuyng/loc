package vn.loc.transaction;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param answerTimeout   how long a PENDING transfer waits for the bank before it becomes UNKNOWN
 * @param dispatchTimeout how long a transfer may stay PROCESSING, in case its event was lost to the dead letter topic
 * @param giveUpAfter     when automatic checks stop and reconciliation takes over; the money stays on hold
 */
@Validated
@ConfigurationProperties("loc.transfer")
record TransferProperties(
        @NotNull Duration answerTimeout, @NotNull Duration dispatchTimeout, @NotNull Duration firstCheckDelay,
        @NotNull Duration maxCheckDelay, @NotNull Duration giveUpAfter) {
}
