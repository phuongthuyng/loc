package vn.loc.outbox;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.shared.Correlation;

/** Saves an event in the same transaction as the data it describes. {@link OutboxPublisher} sends it to Kafka later. */
@Service
public class Outbox {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    Outbox(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String topic, String eventType, UUID aggregateId, Object payload) {
        jdbc.sql("""
                INSERT INTO outbox_events (id, topic, event_type, aggregate_id, payload, correlation_id)
                VALUES (:id, :topic, :type, :aggregate, :payload::jsonb, :correlation)""")
                .param("id", UUID.randomUUID()).param("topic", topic).param("type", eventType)
                .param("aggregate", aggregateId).param("payload", json.writeValueAsString(payload))
                .param("correlation", Correlation.current()).update();
    }
}
