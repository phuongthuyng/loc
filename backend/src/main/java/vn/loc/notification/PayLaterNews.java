package vn.loc.notification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;
import vn.loc.shared.Money;

/** News about installments. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class PayLaterNews {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private record Amount(BigDecimal amount, String currency) {
    }

    private record Event(LocalDate day, Amount money) {
    }

    private final Notifications notifications;
    private final JsonMapper json;

    PayLaterNews(Notifications notifications, JsonMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    @KafkaListener(topics = Topics.PAY_LATER, groupId = "notification-pay-later")
    void on(ConsumerRecord<String, String> event) {
        String type = EventHeaders.read(event, EventHeaders.EVENT_TYPE);
        Event news = json.readValue(event.value(), Event.class);
        String money = new Money(news.money().amount(), news.money().currency()).inVietnamese();
        String day = DAY.format(news.day());
        String[] text = switch (type) {
            case "pay-later.due-soon" -> new String[] {"Sắp đến hạn trả sau", money + ", hạn trả " + day};
            case "pay-later.due-today" -> new String[] {"Hôm nay là hạn trả sau", "Trả " + money + " để không mất phí trễ hạn"};
            case "pay-later.autopaid" -> new String[] {"Đã tự trả " + money, "Kỳ trả sau ngày " + day + ", trừ từ tài khoản Lộc"};
            case "pay-later.autopay-failed" -> new String[] {"Chưa tự trả được khoản trả sau", "Tài khoản không đủ " + money + ". Nạp thêm để trả hôm nay"};
            case "pay-later.overdue" -> new String[] {"Khoản trả sau đã trễ hạn", "Cần trả " + money + ", hạn trả là " + day};
            case "pay-later.reported" -> new String[] {"Khoản trễ hạn đã được ghi nhận", "Lịch sử tín dụng của bạn có một khoản trễ. Cần trả " + money};
            case "pay-later.review-again" -> new String[] {"Bạn có thể xin Trả sau lại", "Lộc sẽ xét lại hạn mức cho bạn"};
            default -> null;
        };
        if (text != null) {
            notifications.send(UUID.fromString(event.key()), Category.CREDIT, type + ":" + news.day(), text[0], text[1], "/pay-later");
        }
    }
}
