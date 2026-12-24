package vn.loc.transaction;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;

@Component
class TransferEvents {

    static final String REQUESTED = "transfer.requested";
    static final String SUCCEEDED = "transfer.succeeded";
    static final String FAILED = "transfer.failed";
    static final String REVERSED = "transfer.reversed";

    record Payload(UUID transactionId, String reference) {
    }

    private final Outbox outbox;

    TransferEvents(Outbox outbox) {
        this.outbox = outbox;
    }

    void publish(String type, Transaction t) {
        outbox.append(Topics.TRANSACTIONS, type, t.id(), new Payload(t.id(), t.reference()));
    }
}
