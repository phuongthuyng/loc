package vn.loc.ledger;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.Money;

/**
 * The only code that changes a balance. Every write joins the caller's transaction, so a business record and its
 * journal entry are saved together or not at all.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class Ledger {

    public enum OwnerType {
        CUSTOMER, MERCHANT
    }

    private static final String REVERSAL = "REVERSAL";

    /** Money booked on a bank account of the ledger that no statement has confirmed yet. */
    public record Uncleared(UUID referenceId, Money money) {
    }

    private final JdbcClient jdbc;

    Ledger(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public UUID openAccount(OwnerType ownerType, UUID ownerId, AccountKind kind, String currency) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO ledger_accounts (id, owner_type, owner_id, kind, normal_side, currency)
                VALUES (:id, :ownerType, :owner, :kind, :side, :currency)""")
                .param("id", id).param("ownerType", ownerType.name()).param("owner", ownerId).param("kind", kind.name())
                .param("side", kind.normalSide().name()).param("currency", currency).update();
        jdbc.sql("INSERT INTO account_balances (account_id, system_account) VALUES (:id, false)")
                .param("id", id).update();
        return id;
    }

    /** For accounts a customer only gets with the first use of a product. */
    public UUID openIfMissing(OwnerType ownerType, UUID ownerId, AccountKind kind, String currency) {
        return accountOf(ownerType, ownerId, kind, currency).orElseGet(() -> {
            // Two first uses at the same moment must end with one account.
            jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))").param("key", ownerId + kind.name() + currency)
                    .query((rs, n) -> true).single();
            return accountOf(ownerType, ownerId, kind, currency)
                    .orElseGet(() -> openAccount(ownerType, ownerId, kind, currency));
        });
    }

    private Optional<UUID> accountOf(OwnerType ownerType, UUID ownerId, AccountKind kind, String currency) {
        return jdbc.sql("""
                SELECT id FROM ledger_accounts
                WHERE owner_type = :ownerType AND owner_id = :owner AND kind = :kind AND currency = :currency""")
                .param("ownerType", ownerType.name()).param("owner", ownerId).param("kind", kind.name())
                .param("currency", currency).query(UUID.class).optional();
    }

    @Transactional(readOnly = true)
    public UUID systemAccount(AccountKind kind, String currency) {
        return jdbc.sql("SELECT id FROM ledger_accounts WHERE owner_type = 'SYSTEM' AND kind = :kind AND currency = :currency")
                .param("kind", kind.name()).param("currency", currency).query(UUID.class).single();
    }

    @Transactional(readOnly = true)
    public Balance balance(UUID accountId) {
        return jdbc.sql("""
                SELECT b.ledger_balance, b.reserved_balance, a.currency
                FROM account_balances b JOIN ledger_accounts a ON a.id = b.account_id WHERE a.id = :id""")
                .param("id", accountId)
                .query((rs, n) -> new Balance(
                        new Money(rs.getBigDecimal("ledger_balance"), rs.getString("currency")),
                        new Money(rs.getBigDecimal("reserved_balance"), rs.getString("currency"))))
                .single();
    }

    @Transactional(readOnly = true)
    public List<StatementLine> statement(UUID accountId, long beforeId, int limit) {
        return jdbc.sql("""
                SELECT l.id, l.entry_id, e.reference_type, e.reference_id, l.side, l.amount, l.currency, e.created_at
                FROM journal_lines l JOIN journal_entries e ON e.id = l.entry_id
                WHERE l.account_id = :account AND l.id < :before ORDER BY l.id DESC LIMIT :limit""")
                .param("account", accountId).param("before", beforeId).param("limit", limit)
                .query((rs, n) -> new StatementLine(
                        rs.getLong("id"), rs.getObject("entry_id", UUID.class),
                        Reference.Type.valueOf(rs.getString("reference_type")), rs.getObject("reference_id", UUID.class),
                        Side.valueOf(rs.getString("side")), new Money(rs.getBigDecimal("amount"), rs.getString("currency")),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    /** In how many months since then money arrived. */
    @Transactional(readOnly = true)
    public int monthsWithMoneyIn(UUID accountId, OffsetDateTime since) {
        return jdbc.sql("""
                SELECT count(DISTINCT date_trunc('month', e.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh'))
                FROM journal_lines l JOIN journal_entries e ON e.id = l.entry_id
                WHERE l.account_id = :account AND l.side = 'CREDIT' AND e.reversal_of IS NULL AND e.created_at >= :since""")
                .param("account", accountId).param("since", since).query(Integer.class).single();
    }

    /** Every line that was written for one business record, oldest first. */
    @Transactional(readOnly = true)
    public List<EntryLine> entriesOf(Reference reference) {
        return jdbc.sql("""
                SELECT e.id, e.purpose, a.kind, l.side, l.amount, l.currency, e.created_at
                FROM journal_entries e JOIN journal_lines l ON l.entry_id = e.id JOIN ledger_accounts a ON a.id = l.account_id
                WHERE e.reference_type = :type AND e.reference_id = :id ORDER BY l.id""")
                .param("type", reference.type().name()).param("id", reference.id())
                .query((rs, n) -> new EntryLine(
                        rs.getObject("id", UUID.class), rs.getString("purpose"), AccountKind.valueOf(rs.getString("kind")),
                        Side.valueOf(rs.getString("side")), new Money(rs.getBigDecimal("amount"), rs.getString("currency")),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()))
                .list();
    }

    /**
     * Locks balances in id order, so two transfers in opposite directions cannot wait for each other. A caller that
     * will touch several accounts must lock them all here before anything else.
     */
    public void lock(Collection<UUID> accountIds) {
        jdbc.sql("SELECT account_id FROM account_balances WHERE account_id IN (:ids) ORDER BY account_id FOR UPDATE")
                .param("ids", accountIds).query(UUID.class).list();
    }

    /** Reserves money for a pending transaction. Returns false, and changes nothing, when it is not available. */
    public boolean tryHold(Reference reference, UUID accountId, Money money) {
        lock(List.of(accountId));
        if (balance(accountId).available().minus(money).amount().signum() < 0) {
            return false;
        }
        jdbc.sql("""
                INSERT INTO holds (id, account_id, reference_type, reference_id, amount, currency, status)
                VALUES (:id, :account, :type, :reference, :amount, :currency, 'ACTIVE')""")
                .param("id", UUID.randomUUID()).param("account", accountId)
                .param("type", reference.type().name()).param("reference", reference.id())
                .param("amount", money.amount()).param("currency", money.currency()).update();
        changeBalance(accountId, BigDecimal.ZERO, money.amount());
        return true;
    }

    /** Gives held money back. Nothing was booked, so nothing is written to the journal. */
    public void release(Reference reference) {
        closeHold(reference, "RELEASED");
    }

    /** Turns held money into a final journal entry. */
    public UUID capture(Reference reference, String purpose, List<Posting> postings) {
        lock(Stream.concat(Stream.of(activeHold(reference).accountId()), postings.stream().map(Posting::accountId))
                .distinct().toList());
        closeHold(reference, "CAPTURED");
        return post(reference, purpose, postings);
    }

    public UUID post(Reference reference, String purpose, List<Posting> postings) {
        lock(postings.stream().map(Posting::accountId).distinct().toList());
        return insert(reference, purpose, null, postings);
    }

    /** Books at once, without a hold. Returns false, and changes nothing, when a customer or a shop has too little money. */
    public boolean tryPost(Reference reference, String purpose, List<Posting> postings) {
        lock(postings.stream().map(Posting::accountId).distinct().toList());
        if (!postings.stream().allMatch(this::isCovered)) {
            return false;
        }
        insert(reference, purpose, null, postings);
        return true;
    }

    /**
     * Undoes an entry with a new one that mirrors it. Returns false, and changes nothing, when someone no longer has the
     * money that would have to go back.
     */
    public boolean tryReverse(Reference reference, String purpose) {
        UUID original = jdbc.sql("""
                SELECT id FROM journal_entries
                WHERE reference_type = :type AND reference_id = :id AND purpose = :purpose""")
                .param("type", reference.type().name()).param("id", reference.id()).param("purpose", purpose)
                .query(UUID.class).single();
        List<Posting> mirrored = jdbc.sql("SELECT account_id, side, amount, currency FROM journal_lines WHERE entry_id = :entry")
                .param("entry", original)
                .query((rs, n) -> new Posting(rs.getObject("account_id", UUID.class),
                        Side.valueOf(rs.getString("side")).opposite(),
                        new Money(rs.getBigDecimal("amount"), rs.getString("currency"))))
                .list();
        lock(mirrored.stream().map(Posting::accountId).distinct().toList());
        if (!mirrored.stream().allMatch(this::isCovered)) {
            return false;
        }
        insert(reference, REVERSAL, original, mirrored);
        return true;
    }

    /** Customers and shops cannot go below zero, system accounts can. */
    private boolean isCovered(Posting posting) {
        return jdbc.sql("""
                SELECT b.system_account OR a.normal_side = :side OR b.ledger_balance - b.reserved_balance >= :amount
                FROM account_balances b JOIN ledger_accounts a ON a.id = b.account_id WHERE a.id = :id""")
                .param("side", posting.side().name()).param("amount", posting.money().amount()).param("id", posting.accountId())
                .query(Boolean.class).single();
    }

    /**
     * What was booked on a bank account up to a moment and has not been cleared since. A reversal does not count,
     * because it says nothing about what happened at the bank.
     */
    @Transactional(readOnly = true)
    public List<Uncleared> uncleared(AccountKind kind, Reference.Type type, String currency, OffsetDateTime until) {
        return jdbc.sql("""
                SELECT e.reference_id, abs(sum(CASE l.side WHEN 'DEBIT' THEN l.amount ELSE -l.amount END)) AS amount
                FROM journal_lines l JOIN journal_entries e ON e.id = l.entry_id
                WHERE l.account_id = :account AND e.reference_type = :type AND e.purpose <> 'REVERSAL'
                GROUP BY e.reference_id
                HAVING sum(CASE l.side WHEN 'DEBIT' THEN l.amount ELSE -l.amount END) <> 0 AND min(e.created_at) <= :until""")
                .param("account", systemAccount(kind, currency)).param("type", type.name()).param("until", until)
                .query((rs, n) -> new Uncleared(rs.getObject("reference_id", UUID.class),
                        new Money(rs.getBigDecimal("amount"), currency)))
                .list();
    }

    private UUID insert(Reference reference, String purpose, UUID reversalOf, List<Posting> postings) {
        UUID entryId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO journal_entries (id, reference_type, reference_id, purpose, reversal_of)
                VALUES (:id, :type, :reference, :purpose, :reversalOf)""")
                .param("id", entryId).param("type", reference.type().name()).param("reference", reference.id())
                .param("purpose", purpose).param("reversalOf", reversalOf).update();
        for (Posting posting : postings) {
            book(entryId, posting);
        }
        return entryId;
    }

    @Transactional(readOnly = true)
    public boolean isPosted(Reference reference, String purpose) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM journal_entries
                               WHERE reference_type = :type AND reference_id = :id AND purpose = :purpose)""")
                .param("type", reference.type().name()).param("id", reference.id()).param("purpose", purpose)
                .query(Boolean.class).single();
    }

    private void book(UUID entryId, Posting posting) {
        var account = jdbc.sql("SELECT normal_side, currency FROM ledger_accounts WHERE id = :id")
                .param("id", posting.accountId())
                .query((rs, n) -> new AccountRow(Side.valueOf(rs.getString("normal_side")), rs.getString("currency")))
                .single();
        Money money = posting.money();
        if (!account.currency().equals(money.currency())) {
            throw new IllegalArgumentException("cannot book " + money.currency() + " on a " + account.currency() + " account");
        }
        jdbc.sql("""
                INSERT INTO journal_lines (entry_id, account_id, side, amount, currency)
                VALUES (:entry, :account, :side, :amount, :currency)""")
                .param("entry", entryId).param("account", posting.accountId()).param("side", posting.side().name())
                .param("amount", money.amount()).param("currency", money.currency()).update();
        boolean increases = posting.side() == account.normalSide();
        changeBalance(posting.accountId(), increases ? money.amount() : money.amount().negate(), BigDecimal.ZERO);
    }

    private Hold activeHold(Reference reference) {
        return jdbc.sql("""
                SELECT account_id, amount FROM holds
                WHERE reference_type = :type AND reference_id = :id AND status = 'ACTIVE'""")
                .param("type", reference.type().name()).param("id", reference.id())
                .query((rs, n) -> new Hold(rs.getObject("account_id", UUID.class), rs.getBigDecimal("amount")))
                .single();
    }

    private void closeHold(Reference reference, String status) {
        Hold hold = activeHold(reference);
        lock(List.of(hold.accountId()));
        int closed = jdbc.sql("""
                UPDATE holds SET status = :status, closed_at = now()
                WHERE reference_type = :type AND reference_id = :id AND status = 'ACTIVE'""")
                .param("status", status).param("type", reference.type().name()).param("id", reference.id()).update();
        if (closed != 1) {
            throw new IllegalStateException("hold for " + reference + " is already closed");
        }
        changeBalance(hold.accountId(), BigDecimal.ZERO, hold.amount().negate());
    }

    private void changeBalance(UUID accountId, BigDecimal ledgerDelta, BigDecimal reservedDelta) {
        jdbc.sql("""
                UPDATE account_balances
                SET ledger_balance = ledger_balance + :ledger, reserved_balance = reserved_balance + :reserved,
                    version = version + 1, updated_at = now()
                WHERE account_id = :id""")
                .param("ledger", ledgerDelta).param("reserved", reservedDelta).param("id", accountId).update();
    }

    private record AccountRow(Side normalSide, String currency) {
    }

    private record Hold(UUID accountId, BigDecimal amount) {
    }
}
