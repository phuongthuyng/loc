package vn.loc.paymentgateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class PaymentExpiry {

    private final PaymentStore payments;
    private final PaymentRequestService requests;

    PaymentExpiry(PaymentStore payments, PaymentRequestService requests) {
        this.payments = payments;
        this.requests = requests;
    }

    @Scheduled(fixedDelayString = "${loc.worker.expiry-interval}")
    void run() {
        payments.pastExpiry().forEach(requests::expire);
    }
}
