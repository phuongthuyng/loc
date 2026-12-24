package vn.loc.reconciliation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.loc.ledger.Reference;

/** What other modules may know about the comparison with the bank. */
@Service
public class ReconciliationResults {

    /** @param until orders finished after this moment were not looked at */
    public record ClosedDay(LocalDate date, OffsetDateTime until) {
    }

    private final ItemStore items;
    private final JdbcClient jdbc;

    ReconciliationResults(ItemStore items, JdbcClient jdbc) {
        this.items = items;
        this.jdbc = jdbc;
    }

    /** The latest day, once it was compared and unless the ledger itself did not add up. */
    public Optional<ClosedDay> lastClosedDay() {
        return jdbc.sql("""
                SELECT run_date AS date, covers_until AS until FROM reconciliation_runs
                WHERE run_date = (SELECT max(run_date) FROM reconciliation_runs) AND status = 'COMPLETED' AND accounts_off = 0""")
                .query(ClosedDay.class).optional();
    }

    /** Orders of one kind that someone still has to look at. */
    public Set<UUID> openOrders(Reference.Type type) {
        return items.open().stream().filter(item -> type.name().equals(item.referenceType())).map(Item::referenceId)
                .collect(Collectors.toSet());
    }
}
