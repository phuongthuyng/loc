package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.bank.BankOrderStatus;
import vn.loc.paymentgateway.PaymentAttempt.Method;
import vn.loc.shared.Money;

@Repository
class PaymentStore {

    private final JdbcClient jdbc;

    PaymentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false when the shop already has a payment for this order. */
    boolean insert(UUID id, UUID merchantId, String orderCode, String description, Money money, String returnUrl,
            OffsetDateTime expiresAt) {
        return jdbc.sql("""
                INSERT INTO payments (id, merchant_id, order_code, description, amount, currency, return_url, status, expires_at)
                VALUES (:id, :merchant, :order, :description, :amount, :currency, :returnUrl, 'PENDING', :expires)
                ON CONFLICT (merchant_id, order_code) DO NOTHING""")
                .param("id", id).param("merchant", merchantId).param("order", orderCode).param("description", description)
                .param("amount", money.amount()).param("currency", money.currency()).param("returnUrl", returnUrl)
                .param("expires", expiresAt).update() == 1;
    }

    Optional<Payment> find(UUID id) {
        return jdbc.sql("SELECT * FROM payments WHERE id = :id").param("id", id).query(Payment.class).optional();
    }

    /** Taken before a payment or an attempt changes, and before a refund is created. */
    Optional<Payment> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM payments WHERE id = :id FOR UPDATE").param("id", id).query(Payment.class).optional();
    }

    Payment ofOrderForUpdate(UUID merchantId, String orderCode) {
        return jdbc.sql("SELECT * FROM payments WHERE merchant_id = :merchant AND order_code = :order FOR UPDATE")
                .param("merchant", merchantId).param("order", orderCode).query(Payment.class).single();
    }

    List<Payment> latest(UUID merchantId, int limit) {
        return jdbc.sql("SELECT * FROM payments WHERE merchant_id = :merchant ORDER BY created_at DESC LIMIT :limit")
                .param("merchant", merchantId).param("limit", limit).query(Payment.class).list();
    }

    void reopen(UUID id, OffsetDateTime expiresAt) {
        jdbc.sql("UPDATE payments SET status = 'PENDING', expires_at = :expires WHERE id = :id AND status <> 'SUCCEEDED'")
                .param("expires", expiresAt).param("id", id).update();
    }

    void markPaid(UUID id, BigDecimal feeRate, Money fee) {
        int changed = jdbc.sql("""
                UPDATE payments SET status = 'SUCCEEDED', fee_rate = :rate, fee_amount = :fee, paid_at = now()
                WHERE id = :id AND status = 'PENDING'""")
                .param("rate", feeRate).param("fee", fee.amount()).param("id", id).update();
        if (changed != 1) {
            throw new IllegalStateException("payment " + id + " is not waiting for money");
        }
    }

    void markExpired(UUID id) {
        jdbc.sql("UPDATE payments SET status = 'EXPIRED' WHERE id = :id AND status = 'PENDING'").param("id", id).update();
    }

    List<UUID> pastExpiry() {
        return jdbc.sql("""
                SELECT id FROM payments p WHERE status = 'PENDING' AND expires_at <= now()
                    AND NOT EXISTS (SELECT 1 FROM payment_attempts a
                                    WHERE a.payment_id = p.id AND a.status IN ('PROCESSING', 'UNKNOWN'))
                ORDER BY expires_at LIMIT 200""").query(UUID.class).list();
    }

    PaymentAttempt addAttempt(UUID paymentId, Method method, String reference, UUID payerAccountId) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO payment_attempts (id, payment_id, attempt_no, method, status, reference, payer_account_id)
                VALUES (:id, :payment, (SELECT count(*) + 1 FROM payment_attempts WHERE payment_id = :payment),
                    :method, 'PROCESSING', :reference, :payer)""")
                .param("id", id).param("payment", paymentId).param("method", method.name())
                .param("reference", reference).param("payer", payerAccountId).update();
        return attempt(id);
    }

    PaymentAttempt attempt(UUID id) {
        return jdbc.sql("SELECT * FROM payment_attempts WHERE id = :id").param("id", id).query(PaymentAttempt.class).single();
    }

    Optional<PaymentAttempt> lastAttempt(UUID paymentId) {
        return jdbc.sql("SELECT * FROM payment_attempts WHERE payment_id = :payment ORDER BY attempt_no DESC LIMIT 1")
                .param("payment", paymentId).query(PaymentAttempt.class).optional();
    }

    PaymentAttempt paidAttempt(UUID paymentId) {
        return jdbc.sql("SELECT * FROM payment_attempts WHERE payment_id = :payment AND status = 'SUCCEEDED'")
                .param("payment", paymentId).query(PaymentAttempt.class).single();
    }

    void markReconciled(UUID attemptId) {
        jdbc.sql("UPDATE payment_attempts SET reconciled_at = now() WHERE id = :id").param("id", attemptId).update();
    }

    void moveAttempt(PaymentAttempt attempt, BankOrderStatus to, String failureCode) {
        BankOrderUpdate.move(jdbc, "payment_attempts", attempt.id(), attempt.status(), to, failureCode);
    }
}
