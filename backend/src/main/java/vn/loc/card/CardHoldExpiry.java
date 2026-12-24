package vn.loc.card;

import java.time.Duration;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.loc.shared.ApiException;

/** Frees money that a shop reserved and never took. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class CardHoldExpiry {

    private static final Logger log = LoggerFactory.getLogger(CardHoldExpiry.class);

    private final CardPaymentStore payments;
    private final CardPayments service;
    private final Duration holdTtl;

    CardHoldExpiry(CardPaymentStore payments, CardPayments service, @Value("${loc.card.hold-ttl}") Duration holdTtl) {
        this.payments = payments;
        this.service = service;
        this.holdTtl = holdTtl;
    }

    @Scheduled(fixedDelayString = "${loc.worker.card-interval}")
    void run() {
        for (String networkRef : payments.heldBefore(OffsetDateTime.now().minus(holdTtl))) {
            try {
                service.release(networkRef);
            } catch (ApiException e) {
                log.info("Card payment {} was finished in the meantime", networkRef);
            }
        }
    }
}
