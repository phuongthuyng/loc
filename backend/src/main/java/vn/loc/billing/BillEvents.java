package vn.loc.billing;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;

@Component
class BillEvents {

    static final String PAYMENT_REQUESTED = "service-payment.requested";
    static final String PAYMENT_SUCCEEDED = "service-payment.succeeded";
    static final String PAYMENT_FAILED = "service-payment.failed";
    /** The event of a notice is named after its kind, such as bill.due-soon. */
    static final String BILL = "bill.";

    private record Payload(UUID id) {
    }

    private final Outbox outbox;

    BillEvents(Outbox outbox) {
        this.outbox = outbox;
    }

    void publish(String type, UUID id) {
        outbox.append(Topics.SERVICES, type, id, new Payload(id));
    }
}
