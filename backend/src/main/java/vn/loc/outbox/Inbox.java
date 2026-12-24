package vn.loc.outbox;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Remembers which events a consumer has finished, in the same transaction as the result. */
@Service
public class Inbox {

    private final JdbcClient jdbc;

    Inbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public boolean isDone(String consumer, UUID eventId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM processed_events WHERE consumer = :consumer AND event_id = :event)")
                .param("consumer", consumer).param("event", eventId).query(Boolean.class).single();
    }

    /** Returns false when the event was already finished. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markDone(String consumer, UUID eventId) {
        return jdbc.sql("INSERT INTO processed_events (consumer, event_id) VALUES (:consumer, :event) ON CONFLICT DO NOTHING")
                .param("consumer", consumer).param("event", eventId).update() == 1;
    }
}
