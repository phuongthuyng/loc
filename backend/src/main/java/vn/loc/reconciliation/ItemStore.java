package vn.loc.reconciliation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.bank.StatementLine;
import vn.loc.bank.StatementLine.Direction;
import vn.loc.ledger.Reference;
import vn.loc.reconciliation.Item.Resolution;
import vn.loc.reconciliation.Item.Result;

@Repository
class ItemStore {

    private final JdbcClient jdbc;

    ItemStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns null when the line was read before. */
    UUID insertLine(UUID runId, StatementLine line) {
        UUID id = UUID.randomUUID();
        return jdbc.sql("""
                INSERT INTO bank_statement_lines (id, run_id, provider_ref, reference, direction, amount, currency, booked_at)
                VALUES (:id, :run, :providerRef, :reference, :direction, :amount, :currency, :booked)
                ON CONFLICT (provider_ref) DO NOTHING""")
                .param("id", id).param("run", runId).param("providerRef", line.providerRef())
                .param("reference", line.reference()).param("direction", line.direction().name())
                .param("amount", line.amount()).param("currency", line.currency()).param("booked", line.bookedAt())
                .update() == 1 ? id : null;
    }

    /** @param order null when the statement names an order we never sent */
    void insert(UUID runId, UUID lineId, Reference order, String reference, Direction direction, String currency,
            BigDecimal ledgerAmount, BigDecimal providerAmount, Result result) {
        jdbc.sql("""
                INSERT INTO reconciliation_items (id, run_id, line_id, reference_type, reference_id, reference, direction, currency,
                    ledger_amount, provider_amount, result, resolved_at)
                VALUES (:id, :run, :line, :type, :order, :reference, :direction, :currency, :ledger, :provider, :result,
                    CASE WHEN :result = 'MATCHED' THEN now() END)""")
                .param("id", UUID.randomUUID()).param("run", runId).param("line", lineId)
                .param("type", order == null ? null : order.type().name()).param("order", order == null ? null : order.id())
                .param("reference", reference).param("direction", direction.name()).param("currency", currency)
                .param("ledger", ledgerAmount).param("provider", providerAmount).param("result", result.name()).update();
    }

    Optional<Item> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM reconciliation_items WHERE id = :id FOR UPDATE").param("id", id).query(Item.class).optional();
    }

    List<Item> ofOrder(Reference order) {
        return jdbc.sql("SELECT * FROM reconciliation_items WHERE reference_type = :type AND reference_id = :id")
                .param("type", order.type().name()).param("id", order.id()).query(Item.class).list();
    }

    List<Item> open() {
        return jdbc.sql("SELECT * FROM reconciliation_items WHERE resolved_at IS NULL ORDER BY created_at, reference")
                .query(Item.class).list();
    }

    void resolve(UUID id, Resolution resolution, UUID staffId) {
        jdbc.sql("UPDATE reconciliation_items SET resolution = :resolution, resolved_by = :staff, resolved_at = now() WHERE id = :id")
                .param("resolution", resolution.name()).param("staff", staffId).param("id", id).update();
    }

    void setNote(UUID id, String note) {
        jdbc.sql("UPDATE reconciliation_items SET note = :note WHERE id = :id").param("note", note).param("id", id).update();
    }
}
