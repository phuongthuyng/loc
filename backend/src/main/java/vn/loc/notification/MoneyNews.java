package vn.loc.notification;

import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.card.CardPayments;
import vn.loc.corebanking.BankAccounts;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;
import vn.loc.paymentgateway.ShopPayments;
import vn.loc.shared.Money;
import vn.loc.transaction.TransferLookup;

/** Tells customers when money came in or went out. Runs behind the payments, so it can never hold one up. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class MoneyNews {

    private record GatewayEvent(String paymentId) {
    }

    private final Notifications notifications;
    private final TransferLookup transfers;
    private final ShopPayments shopPayments;
    private final CardPayments cardPayments;
    private final BankAccounts accounts;
    private final JsonMapper json;

    MoneyNews(Notifications notifications, TransferLookup transfers, ShopPayments shopPayments, CardPayments cardPayments,
            BankAccounts accounts, JsonMapper json) {
        this.notifications = notifications;
        this.transfers = transfers;
        this.shopPayments = shopPayments;
        this.cardPayments = cardPayments;
        this.accounts = accounts;
        this.json = json;
    }

    @KafkaListener(topics = {Topics.TRANSACTIONS, Topics.PAYMENTS, Topics.CARDS}, groupId = "notification")
    void on(ConsumerRecord<String, String> event) {
        switch (EventHeaders.read(event, EventHeaders.EVENT_TYPE)) {
            case "transfer.succeeded" -> transfers.find(UUID.fromString(event.key())).ifPresent(this::sent);
            case "transfer.failed" -> transfers.find(UUID.fromString(event.key())).ifPresent(t -> send(t.userId(), t, "failed",
                    "Chưa chuyển được " + t.money().inVietnamese(), "Tới " + t.toName() + ". Tiền vẫn ở trong tài khoản"));
            case "transfer.reversed" -> transfers.find(UUID.fromString(event.key())).ifPresent(t -> send(t.userId(), t, "reversed",
                    "Đã hoàn " + t.money().inVietnamese(), "Kết quả tra soát lệnh chuyển tới " + t.toName()));
            case "payment.succeeded" -> shopPayments.find(json.readValue(event.value(), GatewayEvent.class).paymentId())
                    .ifPresent(p -> paid(p.userId(), "payment:" + p.id(), p.net(), p.shopName()));
            case "card.captured" -> cardPayments.spending(UUID.fromString(event.key()))
                    .ifPresent(p -> paid(p.userId(), "card:" + p.paymentId(), p.net(), p.merchantName()));
            default -> { }
        }
    }

    private void sent(TransferLookup.Summary t) {
        send(t.userId(), t, "sent", "Đã chuyển " + t.money().inVietnamese(), "Tới " + t.toName());
        if (t.internal()) {
            UUID receiver = accounts.byNumber(t.toAccountNo()).orElseThrow().userId();
            notifications.send(receiver, Category.MONEY, "transfer:" + t.id() + ":received", "Nhận " + t.money().inVietnamese(),
                    "Từ " + accounts.ofUser(t.userId()).ownerName(), "/transactions");
        }
    }

    private void send(UUID userId, TransferLookup.Summary t, String what, String title, String body) {
        notifications.send(userId, Category.MONEY, "transfer:" + t.id() + ":" + what, title, body, "/transfer/" + t.id());
    }

    private void paid(UUID userId, String source, Money money, String shop) {
        notifications.send(userId, Category.MONEY, source, "Đã trả " + money.inVietnamese(), shop, "/transactions");
    }
}
