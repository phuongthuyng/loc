package vn.loc.billing;

import java.time.LocalDate;
import java.time.LocalTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.shared.Vietnam;

/** Looks for new bills and pays the ones that pay themselves. One bill that fails does not stop the others. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class BillSchedule {

    private static final Logger log = LoggerFactory.getLogger(BillSchedule.class);

    /** Nobody wants news about a bill at night. */
    private static final LocalTime OPENS = LocalTime.of(8, 0);

    private final BillService bills;

    BillSchedule(BillService bills) {
        this.bills = bills;
    }

    @Scheduled(fixedDelayString = "${loc.worker.bill-interval}")
    void run() {
        if (!LocalTime.now(Vietnam.ZONE).isBefore(OPENS)) {
            run(Vietnam.today());
        }
    }

    void run(LocalDate today) {
        for (var id : bills.toCheck()) {
            try {
                bills.check(id);
            } catch (RuntimeException e) {
                log.warn("The company behind bill {} could not be asked: {}", id, e.toString());
            }
        }
        for (var period : bills.open()) {
            try {
                bills.handle(period, today);
            } catch (BillService.AutopayRefused e) {
                bills.autopayFailed(period.id(), today);
            } catch (RuntimeException e) {
                log.error("Bill period {} could not be handled", period.id(), e);
            }
        }
    }
}
