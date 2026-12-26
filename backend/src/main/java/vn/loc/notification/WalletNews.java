package vn.loc.notification;

import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.function.Function;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import vn.loc.billing.BillService;
import vn.loc.billing.ServicePayments;
import vn.loc.offers.Offers;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;
import vn.loc.wallet.WalletMoves;

/** News about the wallet, bills and phone top-ups. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class WalletNews {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private final Notifications notifications;
    private final WalletMoves moves;
    private final Offers offers;
    private final BillService bills;
    private final ServicePayments payments;

    WalletNews(Notifications notifications, WalletMoves moves, Offers offers, BillService bills, ServicePayments payments) {
        this.notifications = notifications;
        this.moves = moves;
        this.offers = offers;
        this.bills = bills;
        this.payments = payments;
    }

    @KafkaListener(topics = {Topics.WALLETS, Topics.SERVICES}, groupId = "notification-wallet")
    void on(ConsumerRecord<String, String> event) {
        String type = EventHeaders.read(event, EventHeaders.EVENT_TYPE);
        UUID id = UUID.fromString(event.key());
        switch (type) {
            case "wallet.sent" -> moves.sent(id).ifPresent(s -> notifications.send(s.toUserId(), Category.MONEY, "wallet:" + id,
                    "Ví nhận " + s.money().inVietnamese(), "Từ " + s.fromName(), "/wallet"));
            case "wallet-top-up.succeeded" -> bankMove(id, type, "Đã nạp %s vào ví", "Từ %s");
            case "wallet-top-up.failed" -> bankMove(id, type, "Chưa nạp được %s vào ví", "%s từ chối. Tiền chưa bị trừ");
            case "wallet-withdrawal.succeeded" -> bankMove(id, type, "Đã rút %s về ngân hàng", "Tới %s");
            case "wallet-withdrawal.failed" -> bankMove(id, type, "Chưa rút được %s", "%s từ chối. Tiền vẫn ở trong ví");
            case "cashback.paid" -> offers.payout(id).ifPresent(p -> notifications.send(p.userId(), Category.OFFER, "cashback:" + id,
                    "Nhận " + p.money().inVietnamese() + " tiền hoàn", "Tiền hoàn tháng trước đã vào ví", "/offers"));
            case "service-payment.succeeded" -> payments.paid(id).ifPresent(p -> notifications.send(p.userId(), Category.MONEY,
                    "service:" + id + ":paid", (p.automatic() ? "Đã tự trả " : p.topUp() ? "Đã nạp điện thoại, trả " : "Đã trả ")
                            + p.money().inVietnamese(), p.receiver() + ", " + p.customerCode(), "/service-payments/" + id));
            case "service-payment.failed" -> payments.paid(id).ifPresent(p -> notifications.send(p.userId(), Category.MONEY,
                    "service:" + id + ":failed", "Chưa trả được " + p.money().inVietnamese(),
                    p.receiver() + " từ chối. Tiền không bị trừ", "/service-payments/" + id));
            case "bill.due-soon" -> bill(id, type, b -> "Hoá đơn " + b.receiver() + " sắp đến hạn",
                    b -> b.money().inVietnamese() + ", hạn trả " + DAY.format(b.dueOn()));
            case "bill.autopay-tomorrow" -> bill(id, type, b -> "Lộc sắp tự trả hoá đơn " + b.receiver(),
                    b -> b.money().inVietnamese() + " vào ngày " + DAY.format(b.autopayOn()));
            case "bill.autopay-too-high" -> bill(id, type, b -> "Hoá đơn " + b.receiver() + " cao hơn mức tự trả",
                    b -> b.money().inVietnamese() + ". Xem lại rồi trả trước " + DAY.format(b.dueOn()));
            case "bill.autopay-failed" -> bill(id, type, b -> "Chưa tự trả được hoá đơn " + b.receiver(),
                    b -> "Không đủ " + b.money().inVietnamese() + ". Nạp thêm rồi trả trước " + DAY.format(b.dueOn()));
            default -> { }
        }
    }

    private void bankMove(UUID id, String type, String title, String body) {
        moves.bankMove(id).ifPresent(m -> notifications.send(m.userId(), Category.MONEY, type + ":" + id,
                title.formatted(m.money().inVietnamese()), body.formatted(m.bank()), "/wallet/moves/" + id));
    }

    private void bill(UUID id, String type, Function<BillService.Summary, String> title,
            Function<BillService.Summary, String> body) {
        bills.summary(id).ifPresent(b -> notifications.send(b.userId(), Category.BILL, type + ":" + id, title.apply(b),
                body.apply(b), "/bills/" + b.billId()));
    }
}
