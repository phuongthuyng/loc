package vn.loc.transaction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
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
    void move(UUID id, TransactionStatus from, TransactionStatus to, String reason, String source, Duration nextCheck) {
        if (!from.canMoveTo(to)) {
            throw new IllegalStateException("transaction " + id + " cannot move from " + from + " to " + to);
        }
        int moved = jdbc.sql("""
                UPDATE transactions
                SET status = :to, failure_code = CASE WHEN :to = 'FAILED' THEN :reason ELSE failure_code END,
                    next_check_at = CASE WHEN :to = 'UNKNOWN' THEN now() + :delay * interval '1 millisecond' END,
                    version = version + 1, updated_at = now()
                WHERE id = :id AND status = :from""")
                .param("to", to.name()).param("reason", reason).param("delay", nextCheck.toMillis())
                .param("id", id).param("from", from.name()).update();
        if (moved != 1) {
            throw new IllegalStateException("transaction " + id + " is no longer " + from);
        }
        addHistory(id, from, to, reason, source);
    }

    Optional<Transaction> find(UUID id) {
        return jdbc.sql("SELECT * FROM transactions WHERE id = :id").param("id", id).query(TransactionStore::map).optional();
    }

    Optional<Transaction> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM transactions WHERE id = :id FOR UPDATE").param("id", id)
                .query(TransactionStore::map).optional();
    }

    Optional<UUID> idOf(String reference) {
        return jdbc.sql("SELECT id FROM transactions WHERE reference = :reference").param("reference", reference)
                .query(UUID.class).optional();
    }

    Optional<Transaction> ofUser(UUID userId, UUID id) {
        return find(id).filter(t -> t.userId().equals(userId));
    }

    List<Transaction> latestOfUser(UUID userId, int limit) {
        return jdbc.sql("SELECT * FROM transactions WHERE user_id = :user ORDER BY created_at DESC LIMIT :limit")
                .param("user", userId).param("limit", limit).query(TransactionStore::map).list();
    }

    List<UUID> waitingTooLong(TransactionStatus status, Duration age) {
        return jdbc.sql("""
                SELECT id FROM transactions
                WHERE status = :status AND updated_at < now() - :age * interval '1 millisecond'
                ORDER BY updated_at LIMIT 100""")
                .param("status", status.name()).param("age", age.toMillis()).query(UUID.class).list();
    }

    List<UUID> dueForCheck(Duration giveUpAfter) {
        return jdbc.sql("""
                SELECT id FROM transactions
                WHERE status = 'UNKNOWN' AND next_check_at <= now() AND created_at > now() - :age * interval '1 millisecond'
                ORDER BY next_check_at LIMIT 100""")
                .param("age", giveUpAfter.toMillis()).query(UUID.class).list();
    }

    /** Plans the next check and tells whether this worker may do the current one. Each wait is twice as long. */
    boolean claimCheck(UUID id, Duration firstDelay, Duration maxDelay) {
        return jdbc.sql("""
                UPDATE transactions
                SET check_count = check_count + 1,
                    next_check_at = now() + least(:first * power(2, least(check_count + 1, 20)), :max) * interval '1 millisecond'
                WHERE id = :id AND status = 'UNKNOWN' AND next_check_at <= now()""")
                .param("first", firstDelay.toMillis()).param("max", maxDelay.toMillis()).param("id", id).update() == 1;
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
