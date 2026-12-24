package vn.loc.transaction;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Inbox;
import vn.loc.shared.Correlation;

/** Sends requested transfers to the bank. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class BankDispatcher {

    private static final String CONSUMER = "bank-dispatcher";
    private static final int PARTITIONS = 3;

    private final TransactionStore transactions;
    private final BankClient bank;
    private final BankResults results;
    private final Inbox inbox;
    private final TransactionTemplate transaction;

    BankDispatcher(TransactionStore transactions, BankClient bank, BankResults results, Inbox inbox,
            TransactionTemplate transaction) {
        this.transactions = transactions;
        this.bank = bank;
        this.results = results;
        this.inbox = inbox;
        this.transaction = transaction;
    }

    @KafkaListener(topics = TransferEvents.TOPIC, groupId = CONSUMER, concurrency = "" + PARTITIONS)
    void on(ConsumerRecord<String, String> event) {
        if (TransferEvents.REQUESTED.equals(header(event, EventHeaders.EVENT_TYPE))) {
            UUID eventId = UUID.fromString(header(event, EventHeaders.EVENT_ID));
            Correlation.run(header(event, EventHeaders.CORRELATION_ID), () -> dispatch(eventId, UUID.fromString(event.key())));
        }
    }

    /**
     * The bank is called outside a database transaction. If the worker dies right after the call, the event comes back
     * and the same reference is sent again, which the bank recognises.
     */
    private void dispatch(UUID eventId, UUID transactionId) {
        if (inbox.isDone(CONSUMER, eventId)) {
            return;
        }
        Transaction t = transactions.find(transactionId).orElseThrow();
        BankReply reply = t.status() == TransactionStatus.PROCESSING ? bank.submit(t) : null;
        transaction.executeWithoutResult(status -> {
            if (inbox.markDone(CONSUMER, eventId) && reply != null) {
                results.apply(transactionId, reply, "BANK_REPLY");
            }
        });
    }

    private static String header(ConsumerRecord<String, String> event, String name) {
        var header = event.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }

    @Bean
    static NewTopic transactionsTopic() {
        return TopicBuilder.name(TransferEvents.TOPIC).partitions(PARTITIONS).build();
    }

    @Bean
    static NewTopic transactionsDeadLetterTopic() {
        return TopicBuilder.name(TransferEvents.TOPIC + "-dlt").partitions(PARTITIONS).build();
    }
}
