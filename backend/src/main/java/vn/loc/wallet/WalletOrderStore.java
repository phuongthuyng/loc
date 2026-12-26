package vn.loc.wallet;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.bank.BankOrderStatus;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;

/** Top-ups and withdrawals have the same columns in two tables, one for each kind of bank order. */
@Repository
class WalletOrderStore {

    enum Table {
        wallet_top_ups, wallet_withdrawals
    }

    private final JdbcClient jdbc;

    WalletOrderStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    WalletOrder insert(Table table, UUID userId, UUID linkedBankId, Money money) {
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO " + table + """
                 (id, user_id, linked_bank_id, amount, currency, reference, status)
                VALUES (:id, :user, :bank, :amount, :currency, :reference, 'PROCESSING')""")
                .param("id", id).param("user", userId).param("bank", linkedBankId).param("amount", money.amount())
                .param("currency", money.currency()).param("reference", Crypto.newReference("VI")).update();
        return get(table, id);
    }

    Optional<WalletOrder> find(Table table, UUID id) {
        return jdbc.sql("SELECT * FROM " + table + " WHERE id = :id").param("id", id).query(WalletOrder.class).optional();
    }

    WalletOrder get(Table table, UUID id) {
        return find(table, id).orElseThrow();
    }

    WalletOrder getForUpdate(Table table, UUID id) {
        return jdbc.sql("SELECT * FROM " + table + " WHERE id = :id FOR UPDATE").param("id", id).query(WalletOrder.class).single();
    }

    void move(Table table, UUID id, BankOrderStatus to, String failureCode) {
        jdbc.sql("UPDATE " + table + " SET status = :status, failure_code = :code, updated_at = now(), "
                + "next_check_at = CASE WHEN :status = 'UNKNOWN' THEN now() END WHERE id = :id")
                .param("status", to.name()).param("code", failureCode).param("id", id).update();
    }

    /** Top-ups that may still arrive. */
    Money onTheWay(UUID userId) {
        return Money.vnd(jdbc.sql("""
                SELECT coalesce(sum(amount), 0) FROM wallet_top_ups
                WHERE user_id = :user AND status IN ('PROCESSING', 'UNKNOWN')""")
                .param("user", userId).query(BigDecimal.class).single());
    }
}
