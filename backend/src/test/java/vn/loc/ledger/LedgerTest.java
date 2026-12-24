package vn.loc.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.IllegalTransactionStateException;
import vn.loc.IntegrationTest;
import vn.loc.shared.Money;

class LedgerTest extends IntegrationTest {

    @Autowired
    private LedgerCheck check;

    @Test
    void holdThenCaptureTakesTheMoneyOnce() {
        var customer = customerWith(24_680_000);
        Reference reference = newReference();

        assertThat(hold(reference, customer.account().id(), 12_000_000)).isTrue();
        assertThat(balance(customer)).isEqualTo(new Balance(Money.vnd(24_680_000), Money.vnd(12_000_000)));
        assertThat(balance(customer).available()).isEqualTo(Money.vnd(12_680_000));

        capture(reference, customer.account().id(), 12_000_000);
        assertThat(balance(customer)).isEqualTo(new Balance(Money.vnd(12_680_000), Money.vnd(0)));

        assertThatThrownBy(() -> capture(reference, customer.account().id(), 12_000_000)).isInstanceOf(RuntimeException.class);
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(12_680_000));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void releaseGivesTheMoneyBackWithoutAJournalEntry() {
        var customer = customerWith(500_000);
        Reference reference = newReference();
        hold(reference, customer.account().id(), 500_000);

        transaction.executeWithoutResult(status -> ledger.release(reference));

        assertThat(balance(customer)).isEqualTo(new Balance(Money.vnd(500_000), Money.vnd(0)));
        assertThat(entriesFor(reference)).isZero();
    }

    @Test
    void heldMoneyCannotBeHeldAgain() {
        var customer = customerWith(1_000_000);

        assertThat(hold(newReference(), customer.account().id(), 700_000)).isTrue();
        assertThat(hold(newReference(), customer.account().id(), 700_000)).isFalse();
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(700_000));
    }

    @Test
    void databaseRefusesAnUnbalancedEntry() {
        var customer = customerWith(100_000);
        Reference reference = newReference();

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> ledger.post(reference, "TEST", List.of(
                Posting.debit(customer.account().id(), Money.vnd(50_000)),
                Posting.credit(payable(), Money.vnd(49_999))))))
                .hasStackTraceContaining("is not balanced");

        assertThat(entriesFor(reference)).isZero();
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(100_000));
    }

    @Test
    void databaseRefusesToChangeOrDeleteHistory() {
        customerWith(100_000);

        assertThatThrownBy(() -> jdbc.sql("UPDATE journal_lines SET amount = 1").update()).hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM journal_lines").update()).hasStackTraceContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM journal_entries").update()).hasStackTraceContaining("append-only");
    }

    @Test
    void customerBalanceNeverGoesBelowZero() {
        var customer = customerWith(100_000);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> ledger.post(newReference(), "TEST", List.of(
                Posting.debit(customer.account().id(), Money.vnd(100_001)),
                Posting.credit(payable(), Money.vnd(100_001))))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void writingOutsideATransactionIsRefused() {
        var customer = customerWith(100_000);

        assertThatThrownBy(() -> ledger.tryHold(newReference(), customer.account().id(), Money.vnd(1)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private boolean hold(Reference reference, UUID account, long amount) {
        return transaction.execute(status -> ledger.tryHold(reference, account, Money.vnd(amount)));
    }

    private void capture(Reference reference, UUID account, long amount) {
        transaction.executeWithoutResult(status -> ledger.capture(reference, "TEST", List.of(
                Posting.debit(account, Money.vnd(amount)), Posting.credit(payable(), Money.vnd(amount)))));
    }

    private UUID payable() {
        return ledger.systemAccount(AccountKind.BANK_PAYABLE, Money.VND);
    }

    private int entriesFor(Reference reference) {
        return jdbc.sql("SELECT count(*) FROM journal_entries WHERE reference_id = :id")
                .param("id", reference.id()).query(Integer.class).single();
    }

    private static Reference newReference() {
        return new Reference(Reference.Type.TRANSACTION, UUID.randomUUID());
    }
}
