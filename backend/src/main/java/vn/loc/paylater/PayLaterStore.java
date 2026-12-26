package vn.loc.paylater;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Money;

@Repository
class PayLaterStore {

    enum Status {
        REFUSED, OFFERED, ACTIVE, CLOSED
    }

    record Account(UUID userId, Status status, int monthsUsed, int monthsNeeded, boolean incomeOk, boolean recordOk,
            BigDecimal grantedLimit, BigDecimal creditLimit, String currency, int billingDay, boolean autopay, boolean reminds,
            LocalDate reviewAgainOn, boolean remindReview) {

        Money limit() {
            return new Money(creditLimit, currency);
        }
    }

    record Purchase(UUID id, UUID userId, UUID paymentId, String shopName, String title, String reference, BigDecimal amount,
            BigDecimal refunded, String currency, OffsetDateTime createdAt) {

        /** What the shop kept. */
        Money net() {
            return new Money(amount.subtract(refunded), currency);
        }
    }

    record Installment(UUID purchaseId, int number, LocalDate dueOn, BigDecimal principal, BigDecimal fee, BigDecimal lateFee,
            State status, UUID paymentId) {

        enum State {
            DUE, PAID, CANCELLED
        }
    }

    record Payment(UUID id, UUID userId, BigDecimal amount, String currency, String reference, boolean automatic,
            OffsetDateTime createdAt) {

        Money money() {
            return new Money(amount, currency);
        }
    }

    private final JdbcClient jdbc;

    PayLaterStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Account> find(UUID userId) {
        return jdbc.sql("SELECT * FROM pay_later_accounts WHERE user_id = :user").param("user", userId).query(Account.class).optional();
    }

    Optional<Account> findForUpdate(UUID userId) {
        return jdbc.sql("SELECT * FROM pay_later_accounts WHERE user_id = :user FOR UPDATE").param("user", userId)
                .query(Account.class).optional();
    }

    OffsetDateTime customerSince(UUID userId) {
        return jdbc.sql("SELECT created_at FROM users WHERE id = :user").param("user", userId).query(OffsetDateTime.class).single();
    }

    void save(Account a, String job, Money income, Money otherPayments) {
        jdbc.sql("""
                INSERT INTO pay_later_accounts (user_id, status, job, income, other_payments, months_used, months_needed, income_ok,
                    record_ok, granted_limit, credit_limit, currency, billing_day, review_again_on)
                VALUES (:user, :status, :job, :income, :other, :used, :needed, :incomeOk, :recordOk, :limit, :limit, :currency, :day, :again)
                ON CONFLICT (user_id) DO UPDATE SET status = excluded.status, job = excluded.job, income = excluded.income,
                    other_payments = excluded.other_payments, months_used = excluded.months_used,
                    months_needed = excluded.months_needed, income_ok = excluded.income_ok, record_ok = excluded.record_ok,
                    granted_limit = excluded.granted_limit, credit_limit = excluded.credit_limit, billing_day = excluded.billing_day,
                    review_again_on = excluded.review_again_on, remind_review = false, reviewed_at = now()""")
                .param("user", a.userId()).param("status", a.status().name()).param("job", job).param("income", income.amount())
                .param("other", otherPayments.amount()).param("used", a.monthsUsed()).param("needed", a.monthsNeeded())
                .param("incomeOk", a.incomeOk()).param("recordOk", a.recordOk()).param("limit", a.grantedLimit())
                .param("currency", a.currency()).param("day", a.billingDay()).param("again", a.reviewAgainOn()).update();
    }

    void setStatus(UUID userId, Status status) {
        jdbc.sql("""
                UPDATE pay_later_accounts SET status = :status,
                    activated_at = CASE WHEN :status = 'ACTIVE' THEN now() ELSE activated_at END
                WHERE user_id = :user""").param("status", status.name()).param("user", userId).update();
    }

    void change(UUID userId, BigDecimal limit, boolean autopay, boolean reminds, boolean remindReview) {
        jdbc.sql("""
                UPDATE pay_later_accounts SET credit_limit = :limit, autopay = :autopay, reminds = :reminds, remind_review = :review
                WHERE user_id = :user""").param("limit", limit).param("autopay", autopay).param("reminds", reminds)
                .param("review", remindReview).param("user", userId).update();
    }

    void insert(Purchase p, Plan plan) {
        jdbc.sql("""
                INSERT INTO pay_later_purchases (id, user_id, payment_id, shop_name, title, reference, amount, currency)
                VALUES (:id, :user, :payment, :shop, :title, :reference, :amount, :currency)""")
                .param("id", p.id()).param("user", p.userId()).param("payment", p.paymentId()).param("shop", p.shopName())
                .param("title", p.title()).param("reference", p.reference()).param("amount", p.amount())
                .param("currency", p.currency()).update();
        for (Plan.Part part : plan.parts()) {
            jdbc.sql("""
                    INSERT INTO pay_later_installments (purchase_id, number, due_on, principal, fee, status)
                    VALUES (:purchase, :number, :due, :principal, :fee, 'DUE')""")
                    .param("purchase", p.id()).param("number", part.number()).param("due", part.dueOn())
                    .param("principal", part.principal().amount()).param("fee", part.fee().amount()).update();
        }
    }

    List<Purchase> purchases(UUID userId) {
        return jdbc.sql("SELECT * FROM pay_later_purchases WHERE user_id = :user ORDER BY created_at DESC, id").param("user", userId)
                .query(Purchase.class).list();
    }

    Optional<Purchase> ofPayment(UUID paymentId) {
        return jdbc.sql("SELECT * FROM pay_later_purchases WHERE payment_id = :payment").param("payment", paymentId)
                .query(Purchase.class).optional();
    }

    List<Installment> installments(UUID userId) {
        return jdbc.sql("""
                SELECT i.* FROM pay_later_installments i JOIN pay_later_purchases p ON p.id = i.purchase_id
                WHERE p.user_id = :user ORDER BY i.due_on, p.created_at, i.purchase_id, i.number""").param("user", userId)
                .query(Installment.class).list();
    }

    void insert(Payment p) {
        jdbc.sql("""
                INSERT INTO pay_later_payments (id, user_id, amount, currency, reference, automatic)
                VALUES (:id, :user, :amount, :currency, :reference, :automatic)""")
                .param("id", p.id()).param("user", p.userId()).param("amount", p.amount()).param("currency", p.currency())
                .param("reference", p.reference()).param("automatic", p.automatic()).update();
    }

    Optional<Payment> payment(UUID id) {
        return jdbc.sql("SELECT * FROM pay_later_payments WHERE id = :id").param("id", id).query(Payment.class).optional();
    }

    void markPaid(Installment i, Money lateFee, UUID paymentId) {
        jdbc.sql("""
                UPDATE pay_later_installments SET status = 'PAID', late_fee = :late, payment_id = :payment
                WHERE purchase_id = :purchase AND number = :number AND status = 'DUE'""")
                .param("late", lateFee.amount()).param("payment", paymentId).param("purchase", i.purchaseId())
                .param("number", i.number()).update();
    }

    void addRefund(UUID purchaseId, Money money) {
        jdbc.sql("UPDATE pay_later_purchases SET refunded = refunded + :amount WHERE id = :id").param("amount", money.amount())
                .param("id", purchaseId).update();
    }

    /** Nothing is left to pay when the principal is zero. */
    void lower(Installment i, BigDecimal principal, Money fee) {
        boolean over = principal.signum() == 0;
        jdbc.sql("""
                UPDATE pay_later_installments SET principal = :principal, fee = :fee, status = :status
                WHERE purchase_id = :purchase AND number = :number AND status = 'DUE'""")
                .param("principal", principal).param("fee", over ? BigDecimal.ZERO : fee.amount())
                .param("status", over ? "CANCELLED" : "DUE").param("purchase", i.purchaseId()).param("number", i.number()).update();
    }

    /** Customers with something to pay until this day. */
    List<UUID> owingUntil(LocalDate day) {
        return jdbc.sql("""
                SELECT DISTINCT p.user_id FROM pay_later_installments i JOIN pay_later_purchases p ON p.id = i.purchase_id
                WHERE i.status = 'DUE' AND i.due_on <= :day""").param("day", day).query(UUID.class).list();
    }

    List<UUID> toReviewAgain(LocalDate day) {
        return jdbc.sql("""
                SELECT user_id FROM pay_later_accounts
                WHERE status = 'REFUSED' AND remind_review AND review_again_on <= :day""").param("day", day).query(UUID.class).list();
    }

    /** Returns false when the customer already knows. */
    boolean notice(UUID userId, String kind, LocalDate day) {
        return jdbc.sql("INSERT INTO pay_later_notices (user_id, kind, day) VALUES (:user, :kind, :day) ON CONFLICT DO NOTHING")
                .param("user", userId).param("kind", kind).param("day", day).update() == 1;
    }
}
