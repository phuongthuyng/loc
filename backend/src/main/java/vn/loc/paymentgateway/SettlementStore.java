package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.paymentgateway.Settlement.Entry;

@Repository
class SettlementStore {

    /** Paid from a Lộc account, or confirmed by the bank statement. */
    private static final String READY_PAYMENTS = """
            FROM payments p JOIN payment_attempts a ON a.payment_id = p.id AND a.status = 'SUCCEEDED'
            WHERE p.status = 'SUCCEEDED' AND p.paid_at <= :until AND (a.method = 'LOC' OR a.reconciled_at IS NOT NULL)
                AND NOT EXISTS (SELECT 1 FROM settlement_items i WHERE i.source_type = 'PAYMENT' AND i.source_id = p.id)""";

    private final JdbcClient jdbc;

    SettlementStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Shops that can be paid for a day and have not been. */
    List<UUID> merchantsReady(LocalDate date, OffsetDateTime until) {
        return jdbc.sql("SELECT DISTINCT p.merchant_id " + READY_PAYMENTS + """
                 AND EXISTS (SELECT 1 FROM merchants m WHERE m.id = p.merchant_id AND m.status = 'ACTIVE' AND m.payout_bank IS NOT NULL)
                AND NOT EXISTS (SELECT 1 FROM settlements s WHERE s.merchant_id = p.merchant_id AND s.period_date = :date)""")
                .param("until", until).param("date", date).query(UUID.class).list();
    }

    boolean exists(UUID merchantId, LocalDate date) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM settlements WHERE merchant_id = :merchant AND period_date = :date)")
                .param("merchant", merchantId).param("date", date).query(Boolean.class).single();
    }

    /**
     * Everything that belongs into the next payout. A refund counts as soon as its money is on hold, and its row is locked
     * so that it cannot fail at the same moment.
     */
    List<Entry> collect(UUID merchantId, OffsetDateTime until) {
        List<Entry> sources = new ArrayList<>(jdbc.sql("SELECT 'PAYMENT' AS type, p.id, p.amount, p.fee_amount AS fee "
                + READY_PAYMENTS + " AND p.merchant_id = :merchant")
                .param("until", until).param("merchant", merchantId).query(Entry.class).list());
        sources.addAll(jdbc.sql("""
                SELECT 'REFUND' AS type, r.id, r.amount, 0 AS fee FROM refunds r JOIN payments p ON p.id = r.payment_id
                WHERE p.merchant_id = :merchant
                    AND (r.status <> 'FAILED' OR EXISTS (SELECT 1 FROM settlement_adjustments a WHERE a.refund_id = r.id))
                    AND NOT EXISTS (SELECT 1 FROM settlement_items i WHERE i.source_type = 'REFUND' AND i.source_id = r.id)
                ORDER BY r.id FOR UPDATE OF r""").param("merchant", merchantId).query(Entry.class).list());
        sources.addAll(jdbc.sql("""
                SELECT 'ADJUSTMENT' AS type, a.id, a.amount, 0 AS fee FROM settlement_adjustments a
                WHERE a.merchant_id = :merchant
                    AND NOT EXISTS (SELECT 1 FROM settlement_items i WHERE i.source_type = 'ADJUSTMENT' AND i.source_id = a.id)""")
                .param("merchant", merchantId).query(Entry.class).list());
        return sources;
    }

    /** Paid orders the bank statement has not shown yet. */
    BigDecimal waitingForStatement(UUID merchantId) {
        return jdbc.sql("""
                SELECT coalesce(sum(p.amount), 0) FROM payments p
                JOIN payment_attempts a ON a.payment_id = p.id AND a.status = 'SUCCEEDED'
                WHERE p.merchant_id = :merchant AND a.method <> 'LOC' AND a.reconciled_at IS NULL""")
                .param("merchant", merchantId).query(BigDecimal.class).single();
    }

    void insert(Settlement s, List<Entry> sources) {
        jdbc.sql("""
                INSERT INTO settlements (id, merchant_id, period_date, status, gross, fee, refund, adjustment, net, currency, reference)
                VALUES (:id, :merchant, :date, :status, :gross, :fee, :refund, :adjustment, :net, :currency, :reference)""")
                .param("id", s.id()).param("merchant", s.merchantId()).param("date", s.periodDate())
                .param("status", s.status().name()).param("gross", s.gross()).param("fee", s.fee()).param("refund", s.refund())
                .param("adjustment", s.adjustment()).param("net", s.net()).param("currency", s.currency())
                .param("reference", s.reference()).update();
        for (Entry source : sources) {
            jdbc.sql("""
                    INSERT INTO settlement_items (id, settlement_id, source_type, source_id, amount, fee)
                    VALUES (:id, :settlement, :type, :source, :amount, :fee)""")
                    .param("id", UUID.randomUUID()).param("settlement", s.id()).param("type", source.type().name())
                    .param("source", source.id()).param("amount", source.amount()).param("fee", source.fee()).update();
        }
        addHistory(s, null, s.status(), null, null);
    }

    Optional<Settlement> find(UUID id) {
        return jdbc.sql("SELECT * FROM settlements WHERE id = :id").param("id", id).query(Settlement.class).optional();
    }

    Optional<Settlement> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM settlements WHERE id = :id FOR UPDATE").param("id", id).query(Settlement.class).optional();
    }

    List<Settlement> ofMerchant(UUID merchantId, int limit) {
        return jdbc.sql("SELECT * FROM settlements WHERE merchant_id = :merchant ORDER BY period_date DESC LIMIT :limit")
                .param("merchant", merchantId).param("limit", limit).query(Settlement.class).list();
    }

    List<Settlement> latest(SettlementStatus status, int limit) {
        return jdbc.sql("""
                SELECT * FROM settlements WHERE :status::text IS NULL OR status = :status
                ORDER BY period_date DESC, created_at DESC LIMIT :limit""")
                .param("status", status == null ? null : status.name()).param("limit", limit).query(Settlement.class).list();
    }

    List<Settlement.Item> items(UUID settlementId) {
        return jdbc.sql("""
                SELECT i.source_type, coalesce(p.order_code, rp.order_code) AS order_code, coalesce(r.reason, a.reason) AS reason,
                    i.amount, i.fee
                FROM settlement_items i
                LEFT JOIN payments p ON i.source_type = 'PAYMENT' AND p.id = i.source_id
                LEFT JOIN refunds r ON i.source_type = 'REFUND' AND r.id = i.source_id
                LEFT JOIN payments rp ON rp.id = r.payment_id
                LEFT JOIN settlement_adjustments a ON i.source_type = 'ADJUSTMENT' AND a.id = i.source_id
                WHERE i.settlement_id = :id ORDER BY i.source_type, order_code""")
                .param("id", settlementId).query(Settlement.Item.class).list();
    }

    List<Settlement.Change> history(UUID settlementId) {
        return jdbc.sql("""
                SELECT h.from_status, h.to_status, h.reference, h.reason, u.full_name AS staff_name, h.created_at
                FROM settlement_status_history h LEFT JOIN staff_users u ON u.id = h.staff_id
                WHERE h.settlement_id = :id ORDER BY h.id""").param("id", settlementId).query(Settlement.Change.class).list();
    }

    /** The caller must hold the row lock, or have created the row in this transaction. */
    Settlement move(Settlement s, SettlementStatus to, String reason, UUID staffId) {
        if (!s.status().canMoveTo(to)) {
            throw new IllegalStateException("settlement " + s.reference() + " cannot move from " + s.status() + " to " + to);
        }
        jdbc.sql("""
                UPDATE settlements SET status = :to, updated_at = now(),
                    failure_code = CASE WHEN :to = 'FAILED' THEN :reason END,
                    paid_at = CASE WHEN :to = 'PAID' THEN now() END,
                    retry_count = retry_count + CASE WHEN :to = 'RETRYING' THEN 1 ELSE 0 END,
                    next_check_at = CASE WHEN :to = 'UNKNOWN' THEN now() END
                WHERE id = :id""").param("to", to.name()).param("reason", reason).param("id", s.id()).update();
        addHistory(s, s.status(), to, reason, staffId);
        return find(s.id()).orElseThrow();
    }

    /** A new order code after a failed one, so the bank does not take it for the old order. */
    Settlement prepare(Settlement s, String reference, Merchants.PayoutAccount to) {
        jdbc.sql("""
                UPDATE settlements SET reference = :reference, to_bank = :bank, to_account_no = :no, to_name = :name,
                    sent_at = now(), retry_count = 0, check_count = 0
                WHERE id = :id""")
                .param("reference", reference).param("bank", to.bank()).param("no", to.accountNo()).param("name", to.name())
                .param("id", s.id()).update();
        return find(s.id()).orElseThrow();
    }

    /** The next payout collects them again. */
    void releaseItems(UUID settlementId) {
        jdbc.sql("DELETE FROM settlement_items WHERE settlement_id = :id").param("id", settlementId).update();
    }

    void insertAdjustment(UUID id, UUID merchantId, BigDecimal amount, String reason, UUID approvalId) {
        jdbc.sql("""
                INSERT INTO settlement_adjustments (id, merchant_id, amount, reason, approval_id)
                VALUES (:id, :merchant, :amount, :reason, :approval)""")
                .param("id", id).param("merchant", merchantId).param("amount", amount).param("reason", reason)
                .param("approval", approvalId).update();
    }

    /** A refund that was already deducted from a payout has failed, so the next one gives the money back. */
    void returnRefund(UUID merchantId, Refund refund) {
        jdbc.sql("""
                INSERT INTO settlement_adjustments (id, merchant_id, amount, reason, refund_id)
                SELECT :id, :merchant, :amount, 'Refund ' || :reference || ' failed', :refund
                WHERE EXISTS (SELECT 1 FROM settlement_items WHERE source_type = 'REFUND' AND source_id = :refund)""")
                .param("id", UUID.randomUUID()).param("merchant", merchantId).param("amount", refund.amount())
                .param("reference", refund.reference()).param("refund", refund.id()).update();
    }

    boolean ownsAny(UUID merchantId, Set<UUID> attempts, Set<UUID> refunds, Set<UUID> settlements) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM payment_attempts a JOIN payments p ON p.id = a.payment_id
                               WHERE p.merchant_id = :merchant AND a.id = ANY(:attempts))
                    OR EXISTS (SELECT 1 FROM refunds r JOIN payments p ON p.id = r.payment_id
                               WHERE p.merchant_id = :merchant AND r.id = ANY(:refunds))
                    OR EXISTS (SELECT 1 FROM settlements WHERE merchant_id = :merchant AND id = ANY(:settlements))""")
                .param("merchant", merchantId).param("attempts", attempts.toArray(UUID[]::new))
                .param("refunds", refunds.toArray(UUID[]::new)).param("settlements", settlements.toArray(UUID[]::new))
                .query(Boolean.class).single();
    }

    private void addHistory(Settlement s, SettlementStatus from, SettlementStatus to, String reason, UUID staffId) {
        jdbc.sql("""
                INSERT INTO settlement_status_history (settlement_id, from_status, to_status, reference, reason, staff_id)
                VALUES (:id, :from, :to, :reference, :reason, :staff)""")
                .param("id", s.id()).param("from", from == null ? null : from.name()).param("to", to.name())
                .param("reference", s.reference()).param("reason", reason).param("staff", staffId).update();
    }
}
