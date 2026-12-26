package vn.loc.notification;

import java.math.BigDecimal;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.loc.groups.GroupService;
import vn.loc.groups.GroupService.Paid;
import vn.loc.outbox.EventHeaders;
import vn.loc.outbox.Topics;

/** News for the members of a group. */
@Component
@ConditionalOnBooleanProperty("loc.worker.enabled")
class GroupNews {

    private record Reminder(UUID groupId, UUID memberId, UUID toMemberId, BigDecimal amount) {
    }

    private final Notifications notifications;
    private final GroupService groups;
    private final JsonMapper json;

    GroupNews(Notifications notifications, GroupService groups, JsonMapper json) {
        this.notifications = notifications;
        this.groups = groups;
        this.json = json;
    }

    @KafkaListener(topics = Topics.GROUPS, groupId = "notification-groups")
    void on(ConsumerRecord<String, String> event) {
        String type = EventHeaders.read(event, EventHeaders.EVENT_TYPE);
        UUID id = UUID.fromString(event.key());
        switch (type) {
            case "group.expense-added" -> groups.told(id).ifPresent(e -> e.shares().forEach((user, share) ->
                    send(user, type + ":" + id, "Nhóm " + e.groupName() + ": " + e.title(),
                            e.byName() + " thêm khoản " + e.money().inVietnamese() + ", phần của bạn " + share.inVietnamese(), e.groupId())));
            case "group.reminded" -> {
                Reminder reminder = json.readValue(event.value(), Reminder.class);
                var told = groups.reminded(reminder.groupId(), reminder.memberId(), reminder.toMemberId(), reminder.amount());
                send(told.userId(), type + ":" + EventHeaders.read(event, EventHeaders.EVENT_ID), told.toName() + " nhắc bạn trả " + told.money().inVietnamese(),
                        "Nhóm " + told.groupName(), told.groupId());
            }
            case "group.paid" -> groups.paid(id).ifPresent(p -> toReceiver(p, type + ":" + id,
                    p.fromName() + " trả bạn " + p.money().inVietnamese(), "Nhóm " + p.groupName()));
            case "group.cash-reported" -> groups.paid(id).ifPresent(p -> toReceiver(p, type + ":" + id,
                    p.fromName() + " báo đã đưa bạn " + p.money().inVietnamese(), "Xác nhận nếu bạn đã nhận tiền mặt"));
            case "group.cash-confirmed" -> groups.paid(id).ifPresent(p -> toSender(p, type + ":" + id,
                    p.toName() + " đã nhận " + p.money().inVietnamese(), "Khoản nợ trong nhóm " + p.groupName() + " đã xoá"));
            case "group.cash-refused" -> groups.paid(id).ifPresent(p -> toSender(p, type + ":" + id,
                    p.toName() + " chưa nhận được " + p.money().inVietnamese(), "Khoản nợ trong nhóm " + p.groupName() + " vẫn còn"));
            default -> { }
        }
    }

    private void toReceiver(Paid p, String key, String title, String body) {
        send(p.toUserId(), key, title, body, p.groupId());
    }

    private void toSender(Paid p, String key, String title, String body) {
        send(p.fromUserId(), key, title, body, p.groupId());
    }

    private void send(UUID userId, String key, String title, String body, UUID groupId) {
        // People without an account learn about it from the link.
        if (userId != null) {
            notifications.send(userId, Category.GROUP, key, title, body, "/groups/" + groupId);
        }
    }
}
