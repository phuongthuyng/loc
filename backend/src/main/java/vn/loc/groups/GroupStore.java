package vn.loc.groups;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;

@Repository
class GroupStore {

    record Group(UUID id, String name, String inviteCode, OffsetDateTime createdAt, OffsetDateTime settledAt) {
    }

    record Member(UUID id, UUID groupId, UUID userId, String name, OffsetDateTime leftAt) {
    }

    record Expense(UUID id, UUID groupId, String title, BigDecimal amount, String currency, UUID paidBy, UUID createdBy,
            OffsetDateTime createdAt) {
    }

    record Share(UUID expenseId, UUID memberId, BigDecimal amount) {
    }

    enum Method {
        LOC, CASH
    }

    enum PaymentStatus {
        WAITING, DONE, REFUSED
    }

    record Payment(UUID id, UUID groupId, UUID fromMember, UUID toMember, BigDecimal amount, String currency, Method method,
            PaySource source, PaymentStatus status, String reference, OffsetDateTime createdAt) {

        Money money() {
            return new Money(amount, currency);
        }
    }

    record Reminder(UUID fromMember, UUID toMember, OffsetDateTime remindedAt) {
    }

    private record Net(UUID memberId, BigDecimal net) {
    }

    private final JdbcClient jdbc;

    GroupStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    UUID create(String name) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO split_groups (id, name, invite_code) VALUES (:id, :name, :code)")
                .param("id", id).param("name", name).param("code", UUID.randomUUID().toString().replace("-", "")).update();
        return id;
    }

    /** Everything that changes who owes what takes this lock first, so that two changes cannot miss each other. */
    void lock(UUID id) {
        jdbc.sql("SELECT id FROM split_groups WHERE id = :id FOR UPDATE").param("id", id).query(UUID.class).single();
    }

    Group get(UUID id) {
        return jdbc.sql("SELECT * FROM split_groups WHERE id = :id").param("id", id).query(Group.class).single();
    }

    Optional<Group> byInvite(String code) {
        return jdbc.sql("SELECT * FROM split_groups WHERE invite_code = :code").param("code", code).query(Group.class).optional();
    }

    List<Group> of(UUID userId) {
        return jdbc.sql("""
                SELECT g.* FROM split_groups g JOIN split_members m ON m.group_id = g.id
                WHERE m.user_id = :user AND m.left_at IS NULL ORDER BY g.created_at DESC""")
                .param("user", userId).query(Group.class).list();
    }

    void rename(UUID id, String name) {
        jdbc.sql("UPDATE split_groups SET name = :name WHERE id = :id").param("name", name).param("id", id).update();
    }

    void setSettled(UUID id, boolean settled) {
        jdbc.sql("UPDATE split_groups SET settled_at = CASE WHEN :settled THEN now() ELSE settled_at END WHERE id = :id")
                .param("settled", settled).param("id", id).update();
    }

    UUID addMember(UUID groupId, UUID userId, String name) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO split_members (id, group_id, user_id, name) VALUES (:id, :group, :user, :name)")
                .param("id", id).param("group", groupId).param("user", userId).param("name", name).update();
        return id;
    }

    void claimMember(UUID id, UUID userId, String name) {
        jdbc.sql("UPDATE split_members SET user_id = :user, name = :name WHERE id = :id")
                .param("user", userId).param("name", name).param("id", id).update();
    }

    void removeMember(UUID id) {
        jdbc.sql("UPDATE split_members SET left_at = now() WHERE id = :id").param("id", id).update();
    }

    /** Also members who left, because old expenses still name them. */
    List<Member> members(UUID groupId) {
        return jdbc.sql("SELECT * FROM split_members WHERE group_id = :group ORDER BY joined_at, name").param("group", groupId)
                .query(Member.class).list();
    }

    UUID addExpense(UUID groupId, String title, Money money, UUID paidBy, UUID createdBy, Map<UUID, BigDecimal> shares) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO split_expenses (id, group_id, title, amount, currency, paid_by, created_by)
                VALUES (:id, :group, :title, :amount, :currency, :paidBy, :createdBy)""")
                .param("id", id).param("group", groupId).param("title", title).param("amount", money.amount())
                .param("currency", money.currency()).param("paidBy", paidBy).param("createdBy", createdBy).update();
        shares.forEach((member, amount) -> jdbc.sql("INSERT INTO split_shares (expense_id, member_id, amount) VALUES (:id, :member, :amount)")
                .param("id", id).param("member", member).param("amount", amount).update());
        return id;
    }

    Optional<Expense> expense(UUID id) {
        return jdbc.sql("SELECT * FROM split_expenses WHERE id = :id AND removed_at IS NULL").param("id", id)
                .query(Expense.class).optional();
    }

    void removeExpense(UUID id) {
        jdbc.sql("UPDATE split_expenses SET removed_at = now() WHERE id = :id").param("id", id).update();
    }

    List<Expense> expenses(UUID groupId) {
        return jdbc.sql("SELECT * FROM split_expenses WHERE group_id = :group AND removed_at IS NULL ORDER BY created_at DESC")
                .param("group", groupId).query(Expense.class).list();
    }

    List<Share> shares(UUID groupId) {
        return jdbc.sql("""
                SELECT s.* FROM split_shares s JOIN split_expenses e ON e.id = s.expense_id
                WHERE e.group_id = :group AND e.removed_at IS NULL""").param("group", groupId).query(Share.class).list();
    }

    Payment addPayment(UUID groupId, UUID from, UUID to, Money money, Method method, PaySource source, PaymentStatus status) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO split_payments (id, group_id, from_member, to_member, amount, currency, method, source, status, reference)
                VALUES (:id, :group, :from, :to, :amount, :currency, :method, :source, :status, :reference)""")
                .param("id", id).param("group", groupId).param("from", from).param("to", to).param("amount", money.amount())
                .param("currency", money.currency()).param("method", method.name()).param("source", source == null ? null : source.name())
                .param("status", status.name()).param("reference", Crypto.newReference("CN")).update();
        return payment(id).orElseThrow();
    }

    Optional<Payment> payment(UUID id) {
        return jdbc.sql("SELECT * FROM split_payments WHERE id = :id").param("id", id).query(Payment.class).optional();
    }

    List<Payment> payments(UUID groupId) {
        return jdbc.sql("SELECT * FROM split_payments WHERE group_id = :group AND status <> 'REFUSED' ORDER BY created_at")
                .param("group", groupId).query(Payment.class).list();
    }

    void setStatus(UUID paymentId, PaymentStatus status) {
        jdbc.sql("UPDATE split_payments SET status = :status WHERE id = :id").param("status", status.name()).param("id", paymentId).update();
    }

    /** What each member paid for the others, minus what the others paid for them. */
    Map<UUID, BigDecimal> nets(UUID groupId) {
        Map<UUID, BigDecimal> nets = new HashMap<>();
        jdbc.sql("""
                SELECT member_id, sum(amount) AS net FROM (
                    SELECT paid_by AS member_id, amount FROM split_expenses WHERE group_id = :group AND removed_at IS NULL
                    UNION ALL
                    SELECT s.member_id, -s.amount FROM split_shares s JOIN split_expenses e ON e.id = s.expense_id
                    WHERE e.group_id = :group AND e.removed_at IS NULL
                    UNION ALL
                    SELECT from_member, amount FROM split_payments WHERE group_id = :group AND status = 'DONE'
                    UNION ALL
                    SELECT to_member, -amount FROM split_payments WHERE group_id = :group AND status = 'DONE'
                ) moves GROUP BY member_id""").param("group", groupId).query(Net.class).list()
                .forEach(n -> nets.put(n.memberId(), n.net()));
        return nets;
    }

    List<Reminder> reminders(UUID groupId) {
        return jdbc.sql("SELECT * FROM split_reminders WHERE group_id = :group").param("group", groupId).query(Reminder.class).list();
    }

    /** False when this person was reminded less than a day ago. */
    boolean remind(UUID groupId, UUID from, UUID to) {
        return jdbc.sql("""
                INSERT INTO split_reminders (group_id, from_member, to_member, reminded_at) VALUES (:group, :from, :to, now())
                ON CONFLICT (group_id, from_member, to_member) DO UPDATE SET reminded_at = now()
                WHERE split_reminders.reminded_at < now() - interval '1 day'""")
                .param("group", groupId).param("from", from).param("to", to).update() == 1;
    }
}
