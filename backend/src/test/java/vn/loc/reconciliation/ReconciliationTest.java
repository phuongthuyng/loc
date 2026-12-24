package vn.loc.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.loc.IntegrationTest;
import vn.loc.bank.BankReply.Result;
import vn.loc.bank.StatementLine.Direction;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.LedgerCheck;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.Money;

class ReconciliationTest extends IntegrationTest {

    private static final long AMOUNT = 300_000;

    @Autowired
    private LedgerCheck check;

    private final String toAccount = newPhone() + "77";

    @Test
    void matchingLineClearsTheTransferOnce() {
        bank.onSubmit(toAccount, Result.SUCCEEDED);
        Answer sent = sendAndWaitFor("SUCCEEDED", customerWith(1_000_000));
        var cash = system(AccountKind.BANK_CASH);
        putOnStatement(sent.text("reference"), Direction.OUT, AMOUNT);

        assertThat(reconcileToday().text("status")).isEqualTo("COMPLETED");
        reconcileToday();

        assertThat(entries(sent)).containsExactly("TRANSFER", "TRANSFER", "CLEARING", "CLEARING");
        assertThat(system(AccountKind.BANK_CASH).amount()).isLessThanOrEqualTo(cash.amount().subtract(vnd(AMOUNT)));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void statementSettlesATransferTheBankNeverAnswered() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        var customer = customerWith(1_000_000);
        Answer sent = sendAndWaitFor("UNKNOWN", customer);
        putOnStatement(sent.text("reference"), Direction.OUT, AMOUNT);

        reconcileToday();

        assertThat(status(sent)).isEqualTo("SUCCEEDED");
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(700_000));
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(0));
    }

    @Test
    void transferMissingAtTheBankGoesBackAfterTwoPeopleAgree() {
        bank.onSubmit(toAccount, Result.SUCCEEDED);
        var customer = customerWith(1_000_000);
        Answer sent = sendAndWaitFor("SUCCEEDED", customer);

        reconcileToday();
        JsonNode item = item(sent.text("reference"));
        assertThat(item.path("result").asString()).isEqualTo("LEDGER_ONLY");
        assertThat(balance(customer).ledger()).as("nothing happens by itself").isEqualTo(Money.vnd(700_000));

        Answer proposal = propose(item, "REVERSE");
        assertThat(balance(customer).ledger()).as("one person is not enough").isEqualTo(Money.vnd(700_000));
        assertThat(approve(proposal).status()).isEqualTo(HttpStatus.OK);

        assertThat(status(sent)).isEqualTo("REVERSED");
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(1_000_000));
        assertThat(entries(sent)).containsExactly("TRANSFER", "TRANSFER", "REVERSAL", "REVERSAL");
        assertThat(item(sent.text("reference"))).isNull();
        reconcileToday();
        assertThat(item(sent.text("reference"))).as("not reported again").isNull();
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void differentAmountIsBookedOnTheSuspenseAccount() {
        bank.onSubmit(toAccount, Result.SUCCEEDED);
        Answer sent = sendAndWaitFor("SUCCEEDED", customerWith(1_000_000));
        putOnStatement(sent.text("reference"), Direction.OUT, AMOUNT - 1_000);

        reconcileToday();
        JsonNode item = item(sent.text("reference"));
        assertThat(item.path("result").asString()).isEqualTo("AMOUNT_DIFFERS");
        var before = system(AccountKind.SUSPENSE);

        assertThat(approve(propose(item, "BOOK_DIFFERENCE")).status()).isEqualTo(HttpStatus.OK);

        assertThat(system(AccountKind.SUSPENSE).amount()).isEqualByComparingTo(before.amount().subtract(vnd(1_000)));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void entryWithoutAnOrderIsReportedAndDoesNotStopTheRun() {
        var customer = customerWith(100_000);
        UUID nothing = UUID.randomUUID();
        transaction.executeWithoutResult(status -> ledger.post(new Reference(Reference.Type.TRANSACTION, nothing), "TEST", List.of(
                Posting.debit(customer.account().id(), Money.vnd(1_000)),
                Posting.credit(ledger.systemAccount(AccountKind.BANK_PAYABLE, Money.VND), Money.vnd(1_000)))));

        assertThat(reconcileToday().text("status")).isEqualTo("COMPLETED");

        assertThat(item(nothing.toString()).path("result").asString()).isEqualTo("LEDGER_ONLY");
        assertThat(approve(propose(item(nothing.toString()), "REVERSE")).text("code")).isEqualTo("transfer_not_reversible");
    }

    @Test
    void unknownLineIsBookedOnTheSuspenseAccount() {
        String reference = "XX" + UUID.randomUUID().toString().substring(0, 12);
        putOnStatement(reference, Direction.IN, 45_000);

        reconcileToday();
        JsonNode item = item(reference);
        assertThat(item.path("result").asString()).isEqualTo("BANK_ONLY");
        var before = system(AccountKind.SUSPENSE);

        approve(propose(item, "BOOK_DIFFERENCE"));

        assertThat(system(AccountKind.SUSPENSE).amount()).isEqualByComparingTo(before.amount().subtract(vnd(45_000)));
    }

    @Test
    void transferWithoutAnswerForADayIsReleasedByTwoPeople() {
        bank.onSubmit(toAccount, Result.NO_ANSWER);
        var customer = customerWith(1_000_000);
        Answer sent = sendAndWaitFor("UNKNOWN", customer);
        jdbc.sql("UPDATE transactions SET created_at = now() - interval '25 hours' WHERE reference = :ref")
                .param("ref", sent.text("reference")).update();

        reconcileToday();
        JsonNode item = item(sent.text("reference"));
        assertThat(item.path("result").asString()).isEqualTo("NO_ANSWER");
        assertThat(balance(customer).reserved()).isEqualTo(Money.vnd(AMOUNT));

        approve(propose(item, "MARK_FAILED"));

        assertThat(status(sent)).isEqualTo("FAILED");
        assertThat(balance(customer).available()).isEqualTo(Money.vnd(1_000_000));
    }

    @Test
    void onlyAccountantsRunItAndNeverTwiceAtOnce() throws Exception {
        assertThat(post(http(employee("OPERATIONS")), "/api/v1/staff/reconciliation-runs", "{\"date\": \"2026-01-01\"}").status())
                .isEqualTo(HttpStatus.FORBIDDEN);
        bank.onSubmit(toAccount, Result.SUCCEEDED);
        Answer sent = sendAndWaitFor("SUCCEEDED", customerWith(1_000_000));
        putOnStatement(sent.text("reference"), Direction.OUT, AMOUNT);

        List<Answer> answers = atOnce(IntStream.range(0, 5).<Callable<Answer>>mapToObj(i -> this::reconcileToday).toList());

        assertThat(answers).allMatch(a -> a.text("status").equals("COMPLETED") || a.text("code").equals("run_in_progress"));
        assertThat(entries(sent)).containsExactly("TRANSFER", "TRANSFER", "CLEARING", "CLEARING");
    }

    private Answer sendAndWaitFor(String status, Customer customer) {
        Answer sent = post(http(customer), "/api/v1/transfers", """
                {"toBank": "VCB", "toAccountNo": "%s", "toName": "TRAN VAN B", "amount": %d, "pin": "%s"}"""
                .formatted(toAccount, AMOUNT, PIN));
        eventually(() -> assertThat(status(sent)).isEqualTo(status));
        return sent;
    }

    private String status(Answer sent) {
        return jdbc.sql("SELECT status FROM transactions WHERE reference = :ref").param("ref", sent.text("reference"))
                .query(String.class).single();
    }

    private List<String> entries(Answer sent) {
        Answer detail = get(http(employee("ACCOUNTANT")), "/api/v1/staff/transfers/" + sent.text("reference"));
        return StreamSupport.stream(detail.body().path("entries").spliterator(), false).map(e -> e.path("purpose").asString()).toList();
    }

    private Money system(AccountKind kind) {
        return ledger.balance(ledger.systemAccount(kind, Money.VND)).ledger();
    }

    private JsonNode item(String reference) {
        return StreamSupport.stream(get(http(employee("OPERATIONS")), "/api/v1/staff/reconciliation-items").body().spliterator(), false)
                .filter(item -> item.path("reference").asString().equals(reference)).findFirst().orElse(null);
    }

    private Answer propose(JsonNode item, String resolution) {
        return post(http(employee("ACCOUNTANT")), "/api/v1/staff/reconciliation-items/" + item.path("id").asString() + "/resolution",
                "{\"resolution\": \"" + resolution + "\", \"reason\": \"Đã gọi ngân hàng\"}");
    }
}
