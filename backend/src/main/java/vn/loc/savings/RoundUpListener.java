package vn.loc.savings;

import java.math.BigDecimal;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;
import vn.loc.shared.Money;

@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class RoundUpListener {

    /** The part of the event that matters here. */
    private record Spending(UUID userId, BigDecimal amount, String currency) {
    }

    private final Jars jars;
    private final JsonMapper json;

    RoundUpListener(Jars jars, JsonMapper json) {
        this.jars = jars;
        this.json = json;
    }

    @KafkaListener(topics = Topics.SPENDING, groupId = "jar-round-up")
    void on(ConsumerRecord<String, String> event) {
        Spending spending = json.readValue(event.value(), Spending.class);
        jars.roundUp(UUID.fromString(EventHeaders.read(event, EventHeaders.EVENT_ID)), spending.userId(),
                new Money(spending.amount(), spending.currency()));
    }
}
