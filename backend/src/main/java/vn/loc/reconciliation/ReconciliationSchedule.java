package vn.loc.reconciliation;

import java.time.LocalTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.shared.Vietnam;

@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class ReconciliationSchedule {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationSchedule.class);

    private final Reconciliation reconciliation;
    private final ReconciliationProperties properties;

    ReconciliationSchedule(Reconciliation reconciliation, ReconciliationProperties properties) {
        this.reconciliation = reconciliation;
        this.properties = properties;
    }

    /** Looks often and works once a day, so a missed or failed run is repeated soon. */
    @Scheduled(fixedDelayString = "${loc.worker.reconciliation-interval}")
    void run() {
        if (LocalTime.now(Vietnam.ZONE).isBefore(properties.startTime())) {
            return;
        }
        reconciliation.nextDay().ifPresent(day -> {
            var run = reconciliation.run(day);
            log.info("Reconciled {}: {} matched, {} to look at", day, run.matchedCount(), run.mismatchCount());
        });
    }
}
