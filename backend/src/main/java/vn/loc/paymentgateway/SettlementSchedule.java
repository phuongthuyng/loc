package vn.loc.paymentgateway;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.reconciliation.ReconciliationResults;

/** Pays shops once the day has been compared with the bank statement. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class SettlementSchedule {

    private static final Logger log = LoggerFactory.getLogger(SettlementSchedule.class);

    private final ReconciliationResults reconciliation;
    private final SettlementStore settlements;
    private final SettlementService service;

    SettlementSchedule(ReconciliationResults reconciliation, SettlementStore settlements, SettlementService service) {
        this.reconciliation = reconciliation;
        this.settlements = settlements;
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${loc.worker.settlement-interval}")
    void run() {
        reconciliation.lastClosedDay().ifPresent(day -> {
            for (UUID merchantId : settlements.merchantsReady(day.date(), day.until())) {
                try {
                    service.close(merchantId, day);
                } catch (RuntimeException e) {
                    log.error("Could not close {} for shop {}", day.date(), merchantId, e);
                }
            }
        });
    }
}
