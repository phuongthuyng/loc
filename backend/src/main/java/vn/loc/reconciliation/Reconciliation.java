package vn.loc.reconciliation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.bank.Bank;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler.Outcome;
import vn.loc.bank.BankOrderHandler.Source;
import vn.loc.bank.BankOrders;
import vn.loc.bank.BankReply;
import vn.loc.bank.StatementLine;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.LedgerCheck;
import vn.loc.ledger.Reference;
import vn.loc.reconciliation.Item.Resolution;
import vn.loc.reconciliation.Item.Result;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

/**
 * Compares three records of one day: the bank's statement, our orders and the ledger. Whatever agrees is cleared. The
 * rest becomes an open item for a person, and no entry of the past is ever changed.
 */
@Service
class Reconciliation {

    record Run(UUID id, LocalDate runDate, String status, OffsetDateTime coversUntil, int matchedCount, int mismatchCount,
            int accountsOff, OffsetDateTime startedAt, OffsetDateTime finishedAt) {
    }

    static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Logger log = LoggerFactory.getLogger(Reconciliation.class);

    private final Bank bank;
    private final BankOrders orders;
    private final ItemStore items;
    private final Clearing clearing;
    private final Ledger ledger;
    private final LedgerCheck ledgerCheck;
    private final ReconciliationProperties properties;
    private final JdbcClient jdbc;
    private final TransactionTemplate transaction;

    Reconciliation(Bank bank, BankOrders orders, ItemStore items, Clearing clearing, Ledger ledger, LedgerCheck ledgerCheck,
            ReconciliationProperties properties, JdbcClient jdbc, TransactionTemplate transaction) {
        this.bank = bank;
        this.orders = orders;
        this.items = items;
        this.clearing = clearing;
        this.ledger = ledger;
        this.ledgerCheck = ledgerCheck;
        this.properties = properties;
        this.jdbc = jdbc;
        this.transaction = transaction;
    }

    /** Can be repeated for the same day: lines and orders that were handled before are skipped. */
    Run run(LocalDate date) {
        OffsetDateTime now = OffsetDateTime.now();
        LocalDate today = LocalDate.now(VIETNAM);
        if (date.isAfter(today) || date.equals(today) && !properties.sameDay()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "day_not_over", "There is no full statement for this day yet");
        }
        // Taken before the statement is read: the bank always books an order before we hear that it is done.
        OffsetDateTime endOfDay = date.plusDays(1).atStartOfDay(VIETNAM).toOffsetDateTime();
        OffsetDateTime until = now.isBefore(endOfDay) ? now : endOfDay;
        UUID runId = claim(date, until);
        try {
            for (StatementLine line : bank.statement(date)) {
                transaction.executeWithoutResult(status -> compare(runId, line));
            }
            transaction.executeWithoutResult(status -> findMissing(runId, until));
            transaction.executeWithoutResult(status -> findUnanswered(runId));
            finish(runId, ledgerCheck.accountsOutOfBalance());
        } catch (RuntimeException e) {
            jdbc.sql("UPDATE reconciliation_runs SET status = 'FAILED', finished_at = now() WHERE id = :id").param("id", runId).update();
            throw e;
        }
        return latest(date);
    }

    List<Run> latest(int limit) {
        return jdbc.sql("SELECT * FROM reconciliation_runs ORDER BY run_date DESC LIMIT :limit").param("limit", limit)
                .query(Run.class).list();
    }

    /** The first day after the last complete one. Days the system was down are caught up one by one. */
    Optional<LocalDate> nextDay() {
        LocalDate yesterday = LocalDate.now(VIETNAM).minusDays(1);
        LocalDate next = jdbc.sql("""
                SELECT run_date FROM reconciliation_runs
                WHERE status = 'COMPLETED' AND covers_until = (run_date + 1)::timestamp AT TIME ZONE 'Asia/Ho_Chi_Minh'
                ORDER BY run_date DESC LIMIT 1""").query(LocalDate.class).optional().map(day -> day.plusDays(1)).orElse(yesterday);
        return Optional.of(next).filter(day -> !day.isAfter(yesterday));
    }

    private Run latest(LocalDate date) {
        return jdbc.sql("SELECT * FROM reconciliation_runs WHERE run_date = :date").param("date", date).query(Run.class).single();
    }

    /** Two servers, or a server and a person, cannot run the same day together. A run that died is taken over. */
    private UUID claim(LocalDate date, OffsetDateTime until) {
        return jdbc.sql("""
                INSERT INTO reconciliation_runs AS r (id, run_date, status, covers_until) VALUES (:id, :date, 'RUNNING', :until)
                ON CONFLICT (run_date) DO UPDATE SET status = 'RUNNING', covers_until = excluded.covers_until,
                    started_at = now(), finished_at = NULL
                WHERE r.status <> 'RUNNING' OR r.started_at < now() - interval '15 minutes'
                RETURNING id""")
                .param("id", UUID.randomUUID()).param("date", date).param("until", until).query(UUID.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "run_in_progress", "This day is being compared right now"));
    }

    private void compare(UUID runId, StatementLine line) {
        UUID lineId = items.insertLine(runId, line);
        if (lineId == null) {
            return;
        }
        Optional<BankOrders.Found> found = orders.byReference(line.reference());
        if (found.isEmpty()) {
            items.insert(runId, lineId, null, line.reference(), line.direction(), line.currency(), null, line.amount(), Result.BANK_ONLY);
            return;
        }
        BankSide side = BankSide.of(found.get().handler().kind());
        Reference order = side.reference(found.get().id());
        Money money = found.get().handler().order(order.id()).money();
        Result result = result(found.get(), side, order, money, line);
        if (result == Result.MATCHED) {
            clearing.clear(side, order.id(), money, money);
            found.get().handler().matched(order.id());
            items.ofOrder(order).stream().filter(item -> item.resolvedAt() == null)
                    .forEach(item -> items.resolve(item.id(), Resolution.CLEARED_LATER, null));
        }
        items.insert(runId, lineId, order, line.reference(), line.direction(), line.currency(),
                result == Result.BANK_ONLY ? null : money.amount(), line.amount(), result);
    }

    private Result result(BankOrders.Found found, BankSide side, Reference order, Money money, StatementLine line) {
        if (line.direction() != side.direction || !line.currency().equals(money.currency()) || clearing.isCleared(order)
                || wasGivenUp(order)) {
            return Result.BANK_ONLY;
        }
        if (line.amount().compareTo(money.amount()) != 0) {
            return Result.AMOUNT_DIFFERS;
        }
        // An order that is still open gets its result from the statement.
        Outcome outcome = orders.apply(found.handler(), found.id(),
                new BankReply(BankReply.Result.SUCCEEDED, line.providerRef(), null), Source.BANK_STATEMENT);
        return outcome == Outcome.NEEDS_REVIEW ? Result.BANK_ONLY : Result.MATCHED;
    }

    /** People have already decided that the bank did not pay this order. */
    private boolean wasGivenUp(Reference order) {
        return items.ofOrder(order).stream().anyMatch(item -> item.resolution() == Resolution.REVERSE);
    }

    /** Booked by us, but on no statement so far. */
    private void findMissing(UUID runId, OffsetDateTime until) {
        for (BankSide side : BankSide.values()) {
            for (Ledger.Uncleared booked : ledger.uncleared(side.account, Reference.Type.valueOf(side.name()), Money.VND, until)) {
                Reference order = side.reference(booked.referenceId());
                if (items.ofOrder(order).stream().allMatch(item -> item.result() == Result.NO_ANSWER)) {
                    insert(runId, side, order, booked.money(), Result.LEDGER_ONLY);
                }
            }
        }
    }

    private void findUnanswered(UUID runId) {
        for (Item item : items.open()) {
            if (item.result() == Result.NO_ANSWER
                    && !orders.isUnknown(orders.find(BankOrder.Kind.valueOf(item.referenceType()), item.referenceId()))) {
                items.resolve(item.id(), Resolution.CLEARED_LATER, null);
            }
        }
        for (BankOrders.Found found : orders.givenUp()) {
            BankSide side = BankSide.of(found.handler().kind());
            Reference order = side.reference(found.id());
            if (items.ofOrder(order).isEmpty()) {
                insert(runId, side, order, found.handler().order(found.id()).money(), Result.NO_ANSWER);
            }
        }
    }

    private void insert(UUID runId, BankSide side, Reference order, Money money, Result result) {
        // An entry without an order is a mistake of ours, and it must not stop the comparison of everything else.
        String reference = orders.exists(side.orderKind(), order.id())
                ? orders.find(side.orderKind(), order.id()).handler().order(order.id()).reference() : order.id().toString();
        items.insert(runId, null, order, reference, side.direction, money.currency(), money.amount(), null, result);
    }

    private void finish(UUID runId, List<UUID> accountsOff) {
        jdbc.sql("""
                UPDATE reconciliation_runs SET status = 'COMPLETED', finished_at = now(), accounts_off = :off,
                    matched_count = (SELECT count(*) FROM reconciliation_items WHERE run_id = :id AND result = 'MATCHED'),
                    mismatch_count = (SELECT count(*) FROM reconciliation_items WHERE run_id = :id AND result <> 'MATCHED')
                WHERE id = :id""").param("off", accountsOff.size()).param("id", runId).update();
        if (!accountsOff.isEmpty()) {
            log.error("The journal does not add up to the balance of {} accounts: {}", accountsOff.size(), accountsOff);
        }
        int open = items.open().size();
        if (open > 0) {
            log.warn("{} reconciliation items are waiting for a person", open);
        }
    }
}
