package vn.loc.transaction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Money;

@Repository
class TransactionStore {

    private final JdbcClient jdbc;

    TransactionStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void insert(Transaction t, String source) {
        jdbc.sql("""
                INSERT INTO transactions (id, user_id, from_account_id, to_account_id, reference, type, status,
                    to_bank, to_account_no, to_name, note, amount, currency)
                VALUES (:id, :user, :from, :to, :reference, :type, :status, :bank, :accountNo, :name, :note, :amount, :currency)""")
                .param("id", t.id()).param("user", t.userId()).param("from", t.fromAccountId()).param("to", t.toAccountId())
                .param("reference", t.reference()).param("type", t.type().name()).param("status", t.status().name())
                .param("bank", t.toBank()).param("accountNo", t.toAccountNo()).param("name", t.toName()).param("note", t.note())
                .param("amount", t.money().amount()).param("currency", t.money().currency()).update();
        addHistory(t.id(), null, t.status(), null, source);
    }

    /** The caller must hold the row lock, or have created the row in this transaction. */
    void move(UUID id, TransactionStatus from, TransactionStatus to, String reason, String source) {
        if (!from.canMoveTo(to)) {
            throw new IllegalStateException("transaction " + id + " cannot move from " + from + " to " + to);
        }
        int moved = jdbc.sql("""
                UPDATE transactions
                SET status = :to, failure_code = CASE WHEN :to = 'FAILED' THEN :reason ELSE failure_code END,
                    next_check_at = CASE WHEN :to = 'UNKNOWN' THEN now() END,
                    version = version + 1, updated_at = now()
                WHERE id = :id AND status = :from""")
                .param("to", to.name()).param("reason", reason)
                .param("id", id).param("from", from.name()).update();
        if (moved != 1) {
            throw new IllegalStateException("transaction " + id + " is no longer " + from);
        }
        addHistory(id, from, to, reason, source);
    }

    Optional<Transaction> find(UUID id) {
        return jdbc.sql("SELECT * FROM transactions WHERE id = :id").param("id", id).query(TransactionStore::map).optional();
    }

    Optional<Transaction> byReference(String reference) {
        return jdbc.sql("SELECT * FROM transactions WHERE reference = :reference").param("reference", reference)
                .query(TransactionStore::map).optional();
    }

    List<TransferLookup.Change> history(UUID id) {
        return jdbc.sql("""
                SELECT from_status, to_status, reason, source, created_at FROM transaction_status_history
                WHERE transaction_id = :id ORDER BY id""").param("id", id).query(TransferLookup.Change.class).list();
    }

    Optional<Transaction> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM transactions WHERE id = :id FOR UPDATE").param("id", id)
                .query(TransactionStore::map).optional();
    }

    Optional<Transaction> ofUser(UUID userId, UUID id) {
        return find(id).filter(t -> t.userId().equals(userId));
    }

    /** The same amount to the same account, without a result so far. */
    boolean hasOpen(UUID fromAccountId, String bank, String accountNo, Money money) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM transactions WHERE from_account_id = :from AND to_bank = :bank AND to_account_no = :no
                    AND amount = :amount AND currency = :currency AND status IN ('PROCESSING', 'PENDING', 'UNKNOWN'))""")
                .param("from", fromAccountId).param("bank", bank).param("no", accountNo).param("amount", money.amount())
                .param("currency", money.currency()).query(Boolean.class).single();
    }

    List<Transaction> latestOfUser(UUID userId, int limit) {
        return jdbc.sql("SELECT * FROM transactions WHERE user_id = :user ORDER BY created_at DESC LIMIT :limit")
                .param("user", userId).param("limit", limit).query(TransactionStore::map).list();
    }

    /** @param statuses empty for all of them */
    List<TransferLookup.Line> latest(List<TransactionStatus> statuses, UUID userId, int limit) {
        return jdbc.sql("""
                SELECT t.id, t.reference, t.type, t.status, t.user_id, u.full_name AS user_name, t.to_bank, t.to_account_no,
                    t.to_name, t.amount, t.currency, t.check_count, t.created_at
                FROM transactions t JOIN users u ON u.id = t.user_id
                WHERE (cardinality(:statuses::text[]) = 0 OR t.status = ANY(:statuses)) AND (:user::uuid IS NULL OR t.user_id = :user)
                ORDER BY t.created_at DESC LIMIT :limit""")
                .param("statuses", statuses.stream().map(Enum::name).toArray(String[]::new)).param("user", userId)
                .param("limit", limit).query(TransferLookup.Line.class).list();
    }

    String nameOfSender(UUID userId) {
        return jdbc.sql("SELECT full_name FROM users WHERE id = :id").param("id", userId).query(String.class).single();
    }

    private void addHistory(UUID id, TransactionStatus from, TransactionStatus to, String reason, String source) {
        jdbc.sql("""
                INSERT INTO transaction_status_history (transaction_id, from_status, to_status, reason, source)
                VALUES (:id, :from, :to, :reason, :source)""")
                .param("id", id).param("from", from == null ? null : from.name()).param("to", to.name())
                .param("reason", reason).param("source", source).update();
    }

    private static Transaction map(ResultSet rs, int row) throws SQLException {
        return new Transaction(
                rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getObject("from_account_id", UUID.class), rs.getObject("to_account_id", UUID.class),
                rs.getString("reference"), Transaction.Type.valueOf(rs.getString("type")),
                TransactionStatus.valueOf(rs.getString("status")), rs.getString("to_bank"), rs.getString("to_account_no"),
                rs.getString("to_name"), rs.getString("note"),
                new Money(rs.getBigDecimal("amount"), rs.getString("currency")), rs.getString("failure_code"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
