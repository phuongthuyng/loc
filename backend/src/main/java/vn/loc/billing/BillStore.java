package vn.loc.billing;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.billing.Bill.Period;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;
import vn.loc.wallet.PaySource;

@Repository
class BillStore {

    private final JdbcClient jdbc;

    BillStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns the bill the customer already has when it was saved before. */
    UUID save(UUID userId, Provider provider, String customerCode, String customerName) {
        return jdbc.sql("""
                INSERT INTO bills (id, user_id, provider, customer_code, customer_name, checked_on)
                VALUES (:id, :user, :provider, :code, :name, :today)
                ON CONFLICT (user_id, provider, customer_code) WHERE removed_at IS NULL
                DO UPDATE SET customer_name = excluded.customer_name, checked_on = excluded.checked_on
                RETURNING id""")
                .param("id", UUID.randomUUID()).param("user", userId).param("provider", provider.name()).param("code", customerCode)
                .param("name", customerName).param("today", Vietnam.today()).query(UUID.class).single();
    }

    List<Bill> ofUser(UUID userId) {
        return jdbc.sql("SELECT * FROM bills WHERE user_id = :user AND removed_at IS NULL ORDER BY created_at").param("user", userId)
                .query(Bill.class).list();
    }

    Optional<Bill> find(UUID id) {
        return jdbc.sql("SELECT * FROM bills WHERE id = :id AND removed_at IS NULL").param("id", id).query(Bill.class).optional();
    }

    /** Also finds bills the customer has removed since. */
    Bill get(UUID id) {
        return jdbc.sql("SELECT * FROM bills WHERE id = :id").param("id", id).query(Bill.class).single();
    }

    void remove(UUID id) {
        jdbc.sql("UPDATE bills SET removed_at = now(), autopay_source = NULL, autopay_when = NULL, autopay_max = NULL WHERE id = :id")
                .param("id", id).update();
    }

    void setReminds(UUID id, boolean reminds) {
        jdbc.sql("UPDATE bills SET reminds = :reminds WHERE id = :id").param("reminds", reminds).param("id", id).update();
    }

    void setAutopay(UUID id, Autopay autopay) {
        jdbc.sql("UPDATE bills SET autopay_source = :source, autopay_when = :when, autopay_max = :max WHERE id = :id")
                .param("source", autopay == null ? null : autopay.source().name())
                .param("when", autopay == null ? null : autopay.when().name())
                .param("max", autopay == null ? null : autopay.max().amount()).param("id", id).update();
    }

    record Autopay(PaySource source, Bill.When when, Money max) {
    }

    void addPeriod(UUID billId, BillSource.Bill found) {
        jdbc.sql("""
                INSERT INTO bill_periods (id, bill_id, month, amount, currency, used, due_on, issued_on, status, paid_at)
                VALUES (:id, :bill, :month, :amount, 'VND', :used, :due, :today, :status, CASE WHEN :status = 'PAID' THEN now() END)
                ON CONFLICT (bill_id, month) DO NOTHING""")
                .param("id", UUID.randomUUID()).param("bill", billId).param("month", found.month()).param("amount", found.amount())
                .param("used", found.used()).param("due", found.dueOn()).param("today", Vietnam.today())
                .param("status", found.paid() ? "PAID" : "DUE").update();
    }

    void checked(UUID billId) {
        jdbc.sql("UPDATE bills SET checked_on = :today WHERE id = :id").param("today", Vietnam.today()).param("id", billId).update();
    }

    List<UUID> notCheckedSince(LocalDate day) {
        return jdbc.sql("SELECT id FROM bills WHERE removed_at IS NULL AND (checked_on IS NULL OR checked_on < :day) LIMIT 500")
                .param("day", day).query(UUID.class).list();
    }

    List<Period> openPeriods() {
        return jdbc.sql("""
                SELECT p.* FROM bill_periods p JOIN bills b ON b.id = p.bill_id
                WHERE p.status = 'DUE' AND b.removed_at IS NULL ORDER BY p.due_on LIMIT 1000""").query(Period.class).list();
    }

    List<Period> openOf(UUID userId) {
        return jdbc.sql("""
                SELECT p.* FROM bill_periods p JOIN bills b ON b.id = p.bill_id
                WHERE b.user_id = :user AND b.removed_at IS NULL AND p.status <> 'PAID' ORDER BY p.due_on""")
                .param("user", userId).query(Period.class).list();
    }

    Optional<Period> period(UUID id) {
        return jdbc.sql("SELECT * FROM bill_periods WHERE id = :id").param("id", id).query(Period.class).optional();
    }

    Optional<Period> periodForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM bill_periods WHERE id = :id FOR UPDATE").param("id", id).query(Period.class).optional();
    }

    Optional<Period> latest(UUID billId) {
        return jdbc.sql("SELECT * FROM bill_periods WHERE bill_id = :bill ORDER BY month DESC LIMIT 1").param("bill", billId)
                .query(Period.class).optional();
    }

    void setStatus(UUID periodId, Period.Status status) {
        jdbc.sql("UPDATE bill_periods SET status = :status, paid_at = :at WHERE id = :id").param("status", status.name())
                .param("at", status == Period.Status.PAID ? OffsetDateTime.now() : null).param("id", periodId).update();
    }

    /** False when the customer already knows. */
    boolean addNotice(UUID periodId, String kind, LocalDate today) {
        return jdbc.sql("INSERT INTO bill_notices (period_id, kind, told_on) VALUES (:id, :kind, :today) ON CONFLICT DO NOTHING")
                .param("id", periodId).param("kind", kind).param("today", today).update() == 1;
    }

    Optional<LocalDate> toldOn(UUID periodId, String kind) {
        return jdbc.sql("SELECT told_on FROM bill_notices WHERE period_id = :id AND kind = :kind").param("id", periodId)
                .param("kind", kind).query(LocalDate.class).optional();
    }
}
