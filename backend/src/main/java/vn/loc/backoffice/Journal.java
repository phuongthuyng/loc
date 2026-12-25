package vn.loc.backoffice;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Side;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

/** The journal of one day, as accountants read it. */
@Service
class Journal {

    /** @param entries the newest ones, while the totals cover the whole day */
    record Day(LocalDate date, BigDecimal debit, BigDecimal credit, int entryCount, List<Entry> entries) {
    }

    /** @param reference the code of the order behind it, when there is one */
    record Entry(UUID id, String referenceType, UUID referenceId, String reference, String purpose, UUID reversalOf,
            OffsetDateTime createdAt, List<Line> lines) {
    }

    record Line(AccountKind account, Side side, BigDecimal amount, String currency) {
    }

    private record Totals(BigDecimal debit, BigDecimal credit, int entryCount) {
    }

    private record Row(UUID id, String referenceType, UUID referenceId, String reference, String purpose, UUID reversalOf,
            OffsetDateTime createdAt, AccountKind account, Side side, BigDecimal amount, String currency) {

        Entry entry() {
            return new Entry(id, referenceType, referenceId, reference, purpose, reversalOf, createdAt, new ArrayList<>());
        }
    }

    private final JdbcClient jdbc;

    Journal(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Day of(LocalDate date, int limit) {
        OffsetDateTime from = Vietnam.startOf(date);
        OffsetDateTime until = Vietnam.startOf(date.plusDays(1));
        Totals totals = jdbc.sql("""
                SELECT coalesce(sum(l.amount) FILTER (WHERE l.side = 'DEBIT'), 0) AS debit,
                    coalesce(sum(l.amount) FILTER (WHERE l.side = 'CREDIT'), 0) AS credit, count(DISTINCT e.id) AS entry_count
                FROM journal_entries e JOIN journal_lines l ON l.entry_id = e.id
                WHERE e.created_at >= :from AND e.created_at < :until AND l.currency = :currency""")
                .param("from", from).param("until", until).param("currency", Money.VND).query(Totals.class).single();
        List<Entry> entries = new ArrayList<>();
        for (Row row : rows(from, until, limit)) {
            if (entries.isEmpty() || !entries.getLast().id().equals(row.id())) {
                entries.add(row.entry());
            }
            entries.getLast().lines().add(new Line(row.account(), row.side(), row.amount(), row.currency()));
        }
        return new Day(date, totals.debit(), totals.credit(), totals.entryCount(), entries);
    }

    private List<Row> rows(OffsetDateTime from, OffsetDateTime until, int limit) {
        return jdbc.sql("""
                SELECT e.*, a.kind AS account, l.side, l.amount, l.currency,
                    coalesce(t.reference, p.reference, r.reference, s.reference) AS reference
                FROM (SELECT * FROM journal_entries WHERE created_at >= :from AND created_at < :until
                      ORDER BY created_at DESC, id LIMIT :limit) e
                JOIN journal_lines l ON l.entry_id = e.id JOIN ledger_accounts a ON a.id = l.account_id
                LEFT JOIN transactions t ON t.id = e.reference_id LEFT JOIN payment_attempts p ON p.id = e.reference_id
                LEFT JOIN refunds r ON r.id = e.reference_id LEFT JOIN settlements s ON s.id = e.reference_id
                ORDER BY e.created_at DESC, e.id, l.id""")
                .param("from", from).param("until", until).param("limit", limit).query(Row.class).list();
    }
}
