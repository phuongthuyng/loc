package vn.loc.paymentgateway;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.bank.BankOrderStatus;
import vn.loc.bank.BankReply;
import vn.loc.shared.Money;

@Repository
class RefundStore {

    private final JdbcClient jdbc;

    RefundStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Refund insert(UUID paymentId, String reference, Money money, String reason, Caller caller) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO refunds (id, payment_id, reference, amount, currency, reason, status, created_by, api_key_id)
                VALUES (:id, :payment, :reference, :amount, :currency, :reason, 'PROCESSING', :user, :key)""")
                .param("id", id).param("payment", paymentId).param("reference", reference).param("amount", money.amount())
                .param("currency", money.currency()).param("reason", reason).param("user", caller.userId())
                .param("key", caller.apiKeyId()).update();
        return find(id).orElseThrow();
    }

    Optional<Refund> find(UUID id) {
        return jdbc.sql("SELECT * FROM refunds WHERE id = :id").param("id", id).query(Refund.class).optional();
    }

    Refund findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM refunds WHERE id = :id FOR UPDATE").param("id", id).query(Refund.class).single();
    }

    List<Refund> ofPayment(UUID paymentId) {
        return jdbc.sql("SELECT * FROM refunds WHERE payment_id = :payment ORDER BY created_at")
                .param("payment", paymentId).query(Refund.class).list();
    }

    void move(Refund refund, BankOrderStatus to, String failureCode) {
        BankOrderUpdate.move(jdbc, "refunds", refund.id(), refund.status(), to, failureCode);
    }

    void logBankCall(UUID refundId, String action, BankReply.Result result) {
        jdbc.sql("""
                INSERT INTO refund_attempts (id, refund_id, attempt_no, action, result)
                VALUES (:id, :refund, (SELECT count(*) + 1 FROM refund_attempts WHERE refund_id = :refund), :action, :result)""")
                .param("id", UUID.randomUUID()).param("refund", refundId).param("action", action)
                .param("result", result.name()).update();
    }
}
