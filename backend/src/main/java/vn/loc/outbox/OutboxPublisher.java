package vn.loc.outbox;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Sends saved events to Kafka. If it stops after sending and before marking them, they are sent again, so consumers
 * must accept duplicates (see {@link Inbox}).
 */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final int BATCH = 200;
    private static final long PUBLISHER_LOCK = 7_301_001L;

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;

    OutboxPublisher(JdbcClient jdbc, KafkaTemplate<String, String> kafka, TransactionTemplate transaction) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = transaction;
    }

    @Scheduled(fixedDelayString = "${loc.worker.outbox-interval}")
    void publish() {
        try {
            int sent;
            do {
                sent = transaction.execute(status -> publishBatch());
            } while (sent == BATCH);
        } catch (RuntimeException e) {
            log.warn("Could not publish events, they stay in the outbox: {}", e.toString());
        }
    }

    private int publishBatch() {
        // One publisher at a time, otherwise two workers could send events of the same transaction out of order.
        if (!jdbc.sql("SELECT pg_try_advisory_xact_lock(:lock)").param("lock", PUBLISHER_LOCK).query(Boolean.class).single()) {
            return 0;
        }
        List<Event> events = jdbc.sql("""
                SELECT id, topic, event_type, aggregate_id, payload::text AS payload, correlation_id
                FROM outbox_events WHERE published_at IS NULL ORDER BY seq LIMIT :batch""")
                .param("batch", BATCH).query(Event.class).list();
        if (events.isEmpty()) {
            return 0;
        }
        CompletableFuture.allOf(events.stream().map(event -> kafka.send(event.toRecord())).toArray(CompletableFuture[]::new))
                .orTimeout(30, TimeUnit.SECONDS).join();
        jdbc.sql("UPDATE outbox_events SET published_at = now() WHERE id IN (:ids)")
                .param("ids", events.stream().map(Event::id).toList()).update();
        return events.size();
    }

    record Event(UUID id, String topic, String eventType, UUID aggregateId, String payload, String correlationId) {

        ProducerRecord<String, String> toRecord() {
            var message = new ProducerRecord<>(topic, aggregateId.toString(), payload);
            message.headers()
                    .add(EventHeaders.EVENT_ID, bytes(id.toString()))
                    .add(EventHeaders.EVENT_TYPE, bytes(eventType));
            if (correlationId != null) {
                message.headers().add(EventHeaders.CORRELATION_ID, bytes(correlationId));
            }
            return message;
        }

        private static byte[] bytes(String value) {
            return value.getBytes(StandardCharsets.UTF_8);
        }
    }
}
