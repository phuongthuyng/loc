package vn.loc.paymentgateway;

import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;

/** Turns events a shop cares about into webhook messages. {@link WebhookSender} sends them. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class WebhookPlanner {

    private static final Set<String> EVENTS = Set.of(GatewayEvents.PAYMENT_SUCCEEDED, GatewayEvents.PAYMENT_FAILED,
            GatewayEvents.REFUND_SUCCEEDED, GatewayEvents.REFUND_FAILED,
            GatewayEvents.SETTLEMENT_PAID, GatewayEvents.SETTLEMENT_FAILED);

    private final Webhooks webhooks;
    private final JsonMapper json;

    WebhookPlanner(Webhooks webhooks, JsonMapper json) {
        this.webhooks = webhooks;
        this.json = json;
    }

    @KafkaListener(topics = {Topics.PAYMENTS, Topics.REFUNDS, Topics.SETTLEMENTS}, groupId = "webhook-planner")
    void on(ConsumerRecord<String, String> event) {
        String type = EventHeaders.read(event, EventHeaders.EVENT_TYPE);
        if (EVENTS.contains(type)) {
            webhooks.plan(UUID.fromString(EventHeaders.read(event, EventHeaders.EVENT_ID)), type,
                    json.readValue(event.value(), GatewayEvents.Payload.class));
        }
    }
}
