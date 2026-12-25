package vn.loc.dispute;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.dispute.Dispute.Author;
import vn.loc.dispute.Dispute.Outcome;
import vn.loc.dispute.Dispute.Reason;
import vn.loc.dispute.Dispute.Status;

@Repository
class DisputeStore {

    private static final String CASE = """
            SELECT d.*, u.full_name AS user_name, s.full_name AS assigned_to_name, t.reference AS transfer_reference,
                t.status AS transfer_status, t.type = 'INTERNAL_TRANSFER' AS internal, t.to_bank, t.to_account_no, t.to_name,
                t.amount, t.currency
            FROM disputes d JOIN users u ON u.id = d.user_id JOIN transactions t ON t.id = d.transaction_id
            LEFT JOIN staff_users s ON s.id = d.assigned_to""";

    private final JdbcClient jdbc;

    DisputeStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false when the transfer already has an open dispute. */
    boolean insert(UUID id, UUID transactionId, UUID userId, Reason reason) {
        return jdbc.sql("""
                INSERT INTO disputes (id, transaction_id, user_id, reason, status) VALUES (:id, :transaction, :user, :reason, 'OPEN')
                ON CONFLICT (transaction_id) WHERE status <> 'CLOSED' DO NOTHING""")
                .param("id", id).param("transaction", transactionId).param("user", userId).param("reason", reason.name())
                .update() == 1;
    }

    Optional<Dispute> find(UUID id) {
        return jdbc.sql("SELECT * FROM disputes WHERE id = :id").param("id", id).query(Dispute.class).optional();
    }

    Optional<Dispute> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM disputes WHERE id = :id FOR UPDATE").param("id", id).query(Dispute.class).optional();
    }

    List<Dispute> ofUser(UUID userId) {
        return jdbc.sql("SELECT * FROM disputes WHERE user_id = :user ORDER BY created_at DESC LIMIT 50")
                .param("user", userId).query(Dispute.class).list();
    }

    /** Open ones oldest first, because customers wait. */
    List<Dispute.Case> cases(boolean closed, int limit) {
        return jdbc.sql(CASE + (closed ? " WHERE d.status = 'CLOSED' ORDER BY d.updated_at DESC"
                : " WHERE d.status <> 'CLOSED' ORDER BY d.created_at") + " LIMIT :limit")
                .param("limit", limit).query(Dispute.Case.class).list();
    }

    Optional<Dispute.Case> findCase(UUID id) {
        return jdbc.sql(CASE + " WHERE d.id = :id").param("id", id).query(Dispute.Case.class).optional();
    }

    List<UUID> overdue() {
        return jdbc.sql("SELECT id FROM disputes WHERE due_at <= now() ORDER BY due_at LIMIT 100").query(UUID.class).list();
    }

    /** The caller must hold the row lock. */
    void move(UUID id, Status to, Outcome outcome, UUID assignedTo, OffsetDateTime dueAt) {
        jdbc.sql("""
                UPDATE disputes SET status = :to, outcome = :outcome, assigned_to = :staff, due_at = :due, updated_at = now()
                WHERE id = :id""")
                .param("to", to.name()).param("outcome", outcome == null ? null : outcome.name()).param("staff", assignedTo)
                .param("due", dueAt).param("id", id).update();
    }

    void addMessage(UUID id, Author author, UUID staffId, Status status, String text) {
        jdbc.sql("""
                INSERT INTO dispute_messages (dispute_id, author, staff_id, status, text)
                VALUES (:id, :author, :staff, :status, :text)""")
                .param("id", id).param("author", author.name()).param("staff", staffId).param("status", status.name())
                .param("text", text).update();
    }

    List<Dispute.Message> messages(UUID id) {
        return jdbc.sql("SELECT author, status, text, created_at FROM dispute_messages WHERE dispute_id = :id ORDER BY id")
                .param("id", id).query(Dispute.Message.class).list();
    }
}
