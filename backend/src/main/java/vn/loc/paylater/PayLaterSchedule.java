package vn.loc.paylater;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.shared.Vietnam;

/** Looks after installments that are due. One customer that fails does not stop the others. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class PayLaterSchedule {

    private static final Logger log = LoggerFactory.getLogger(PayLaterSchedule.class);
    /** Nobody wants news about a debt at night. */
    private static final LocalTime OPENS = LocalTime.of(8, 0);

    private final PayLater payLater;

    PayLaterSchedule(PayLater payLater) {
        this.payLater = payLater;
    }

    @Scheduled(fixedDelayString = "${loc.worker.pay-later-interval}")
    void run() {
        if (!LocalTime.now(Vietnam.ZONE).isBefore(OPENS)) {
            run(Vietnam.today());
        }
    }

    void run(LocalDate today) {
        each(payLater.toHandle(today), user -> payLater.handle(user, today));
        each(payLater.toReviewAgain(today), user -> payLater.remindOfReview(user, today));
    }

    private static void each(List<UUID> users, Consumer<UUID> work) {
        for (UUID user : users) {
            try {
                work.accept(user);
            } catch (RuntimeException e) {
                log.error("Pay later of customer {} could not be handled", user, e);
            }
        }
    }
}
