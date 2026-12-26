package vn.loc.bank;

import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.bank.BankOrderHandler.Source;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Inbox;
import vn.loc.outbox.Topics;
import vn.loc.shared.Correlation;

/** Sends requested orders to the bank. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class BankDispatcher {

    private static final String CONSUMER = "bank-dispatcher";

    private final BankOrders orders;
    private final BankClient bank;
    private final Inbox inbox;
    private final TransactionTemplate transaction;

    BankDispatcher(BankOrders orders, BankClient bank, Inbox inbox, TransactionTemplate transaction) {
        this.orders = orders;
        this.bank = bank;
        this.inbox = inbox;
        this.transaction = transaction;
    }

    @KafkaListener(topics = {Topics.TRANSACTIONS, Topics.PAYMENTS, Topics.REFUNDS, Topics.SETTLEMENTS, Topics.WALLETS,
            Topics.SERVICES}, groupId = CONSUMER,
            concurrency = "" + Topics.PARTITIONS)
    void on(ConsumerRecord<String, String> event) {
        String type = EventHeaders.read(event, EventHeaders.EVENT_TYPE);
        for (BankOrderHandler handler : orders.handlers()) {
            if (handler.requestedEvent().equals(type)) {
                UUID eventId = UUID.fromString(EventHeaders.read(event, EventHeaders.EVENT_ID));
                Correlation.run(EventHeaders.read(event, EventHeaders.CORRELATION_ID),
                        () -> dispatch(handler, eventId, UUID.fromString(event.key())));
            }
        }
    }

    /**
     * The bank is called outside a database transaction. If the worker dies right after the call, the event comes back
     * and the same reference is sent again, which the bank recognises.
     */
    private void dispatch(BankOrderHandler handler, UUID eventId, UUID id) {
        if (inbox.isDone(CONSUMER, eventId)) {
            return;
        }
        BankReply reply = orders.isProcessing(handler.kind(), id) ? bank.submit(handler.order(id)) : null;
        transaction.executeWithoutResult(status -> {
            if (inbox.markDone(CONSUMER, eventId) && reply != null) {
                orders.apply(handler, id, reply, Source.BANK_REPLY);
            }
        });
    }
}
