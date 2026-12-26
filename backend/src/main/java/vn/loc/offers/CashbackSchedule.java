package vn.loc.offers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Looks often and finds something once a month, so a missed run is made up for soon. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class CashbackSchedule {

    private static final Logger log = LoggerFactory.getLogger(CashbackSchedule.class);

    private final Offers offers;

    CashbackSchedule(Offers offers) {
        this.offers = offers;
    }

    @Scheduled(fixedDelayString = "${loc.worker.offer-interval}")
    void run() {
        offers.owed().forEach(userId -> {
            try {
                offers.payOut(userId);
            } catch (RuntimeException e) {
                log.error("The cashback of customer {} could not be paid", userId, e);
            }
        });
    }
}
