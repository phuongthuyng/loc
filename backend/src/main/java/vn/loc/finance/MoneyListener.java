package vn.loc.finance;

import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;

/** Runs behind the payments, so a mistake here can never slow down or stop one. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class MoneyListener {

    private record GatewayEvent(String paymentId) {
    }

    private final Entries entries;
    private final JsonMapper json;

    MoneyListener(Entries entries, JsonMapper json) {
        this.entries = entries;
        this.json = json;
    }

    @KafkaListener(topics = {Topics.TRANSACTIONS, Topics.PAYMENTS, Topics.REFUNDS, Topics.CARDS, Topics.WALLETS, Topics.SERVICES, Topics.GROUPS},
            groupId = "finance")
    void on(ConsumerRecord<String, String> event) {
        switch (EventHeaders.read(event, EventHeaders.EVENT_TYPE)) {
            case "transfer.succeeded", "transfer.reversed" -> entries.transferChanged(UUID.fromString(event.key()));
            case "payment.succeeded", "refund.succeeded" ->
                    entries.shopPaymentChanged(json.readValue(event.value(), GatewayEvent.class).paymentId());
            case "card.captured", "card.refunded" -> entries.cardPaymentChanged(UUID.fromString(event.key()));
            case "wallet.sent" -> entries.walletMoneySent(UUID.fromString(event.key()));
            case "service-payment.succeeded" -> entries.servicePaid(UUID.fromString(event.key()));
            case "group.paid" -> entries.groupPaid(UUID.fromString(event.key()));
            default -> { }
        }
    }
}
