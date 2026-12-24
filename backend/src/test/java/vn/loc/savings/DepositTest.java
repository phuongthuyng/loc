package vn.loc.savings;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import vn.loc.IntegrationTest;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.LedgerCheck;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

class DepositTest extends IntegrationTest {

    @Autowired
    private Deposits deposits;
    @Autowired
    private SavingsSchedule schedule;
    @Autowired
    private LedgerCheck check;

    @Test
    void openingMovesTheMoneyOnce() {
        var customer = customerWith(15_000_000);
        String key = newKey();

        Answer first = open(customer, key, 10_000_000, 6, false, PIN);
        Answer again = open(customer, key, 10_000_000, 6, false, PIN);

        assertThat(first.status()).isEqualTo(HttpStatus.CREATED);
        assertThat(again.text("id")).isEqualTo(first.text("id"));
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(5_000_000));
        assertThat(inSavings(customer)).isEqualTo(Money.vnd(10_000_000));
        assertThat(open(customer, newKey(), 5_000_001, 6, false, PIN).text("code")).isEqualTo("insufficient_funds");
        assertThat(open(customer, newKey(), 1_000_000, 6, false, "000000").text("code")).isEqualTo("wrong_pin");
        assertThat(open(customer, newKey(), 1_000_000, 7, false, PIN).text("code")).isEqualTo("term_not_offered");
        assertThat(get(http(customer), "/api/v1/savings").body().size()).isEqualTo(1);
    }

    @Test
    void quoteMatchesWhatIsPaid() {
        var customer = customerWith(10_000_000);
        Answer quote = get(http(customer), "/api/v1/savings/quote?amount=10000000&termMonths=12");
        UUID id = opened(customer, 10_000_000, 12, false);

        moveBack(id, 0);
        schedule.run();

        assertThat(balance(customer).ledger().amount()).isEqualTo(quote.body().path("total").path("amount").asString());
        assertThat(status(customer, id)).isEqualTo("PAID_OUT");
        assertThat(inSavings(customer)).isEqualTo(Money.vnd(0));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void closingEarlyOnlyPaysTheLowRate() {
        var customer = customerWith(20_000_000);
        UUID id = opened(customer, 20_000_000, 12, true);
        jdbc.sql("UPDATE savings_deposits SET opened_on = opened_on - 130, matures_on = matures_on - 130 WHERE id = :id")
                .param("id", id).update();
        assertThat(get(http(customer), "/api/v1/savings/" + id).body().path("interest").path("amount").asString())
                .isEqualTo("398904");

        Answer closed = post(http(customer), "/api/v1/savings/" + id + "/closure", "{\"pin\": \"" + PIN + "\"}");

        assertThat(closed.text("status")).isEqualTo("CLOSED_EARLY");
        assertThat(balance(customer).ledger()).as("20 million at 0.1% for 130 days").isEqualTo(Money.vnd(20_007_123));
        assertThat(post(http(customer), "/api/v1/savings/" + id + "/closure", "{\"pin\": \"" + PIN + "\"}").text("code"))
                .isEqualTo("deposit_closed");
    }

    @Test
    void closingOnTheDayItIsOpenedReturnsExactlyTheMoney() {
        var customer = customerWith(1_000_000);
        UUID id = opened(customer, 1_000_000, 1, false);

        post(http(customer), "/api/v1/savings/" + id + "/closure", "{\"pin\": \"" + PIN + "\"}");

        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(1_000_000));
    }

    @Test
    void endOfTermIsPaidOnceEvenWhenTwentyWorkersTry() throws Exception {
        var customer = customerWith(10_000_000);
        UUID id = opened(customer, 10_000_000, 3, false);
        moveBack(id, 0);
        Money expected = Money.vnd(10_000_000).plus(new Money(interestAtMaturity(id), "VND"));

        atOnce(Collections.nCopies(20, () -> {
            deposits.mature(id);
            return null;
        }));

        assertThat(balance(customer).ledger()).isEqualTo(expected);
    }

    @Test
    void renewalCatchesUpAfterTheWorkerWasDown() {
        var customer = customerWith(10_000_000);
        UUID id = opened(customer, 10_000_000, 1, true);
        moveBack(id, 40);

        schedule.run();
        schedule.run();
        schedule.run();

        JsonNode books = get(http(customer), "/api/v1/savings").body();
        assertThat(books.size()).as("two terms have ended, the third is running").isEqualTo(3);
        JsonNode running = books.valueStream().filter(b -> b.path("status").asString().equals("OPEN")).findFirst().orElseThrow();
        assertThat(LocalDate.parse(running.path("maturesOn").asString())).isAfter(Vietnam.today());
        assertThat(LocalDate.parse(running.path("openedOn").asString())).isBeforeOrEqualTo(Vietnam.today());
        assertThat(inSavings(customer).amount()).as("interest earns interest").isEqualTo(running.path("principal").path("amount").asString())
                .isGreaterThan(vnd(10_050_000));
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(0));
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void renewalUsesTheRateOfThatDay() {
        var customer = customerWith(10_000_000);
        UUID id = opened(customer, 10_000_000, 6, true);
        jdbc.sql("UPDATE savings_deposits SET rate = 0.09 WHERE id = :id").param("id", id).update();
        moveBack(id, 0);

        schedule.run();

        assertThat(jdbc.sql("SELECT rate FROM savings_deposits WHERE renewed_from = :id").param("id", id)
                .query(BigDecimal.class).single()).isEqualByComparingTo("0.052");
    }

    @Test
    void switchingRenewalOffPaysOut() {
        var customer = customerWith(1_000_000);
        var stranger = customerWith(0);
        UUID id = opened(customer, 1_000_000, 1, true);
        String url = "/api/v1/savings/" + id + "/renewal";

        assertThat(call(http(stranger), HttpMethod.PUT, url, "{\"renews\": false}").text("code")).isEqualTo("deposit_not_found");
        call(http(customer), HttpMethod.PUT, url, "{\"renews\": false}");
        moveBack(id, 0);
        schedule.run();

        assertThat(status(customer, id)).isEqualTo("PAID_OUT");
    }

    private Answer open(Customer customer, String key, long amount, int months, boolean renews, String pin) {
        return call(http(customer), HttpMethod.POST, "/api/v1/savings", """
                {"amount": %d, "termMonths": %d, "renews": %s, "pin": "%s"}""".formatted(amount, months, renews, pin), key);
    }

    private UUID opened(Customer customer, long amount, int months, boolean renews) {
        return UUID.fromString(open(customer, newKey(), amount, months, renews, PIN).text("id"));
    }

    /** As if the deposit had been opened earlier, so that its term ended some days ago. */
    private void moveBack(UUID id, int daysSinceEnd) {
        jdbc.sql("""
                UPDATE savings_deposits
                SET opened_on = opened_on - (matures_on - :today::date) - :days, matures_on = :today::date - :days WHERE id = :id""")
                .param("today", Vietnam.today()).param("days", daysSinceEnd).param("id", id).update();
    }

    private BigDecimal interestAtMaturity(UUID id) {
        return jdbc.sql("SELECT round(principal * rate * (matures_on - opened_on) / 365) FROM savings_deposits WHERE id = :id")
                .param("id", id).query(BigDecimal.class).single();
    }

    private String status(Customer customer, UUID id) {
        return get(http(customer), "/api/v1/savings/" + id).text("status");
    }

    private Money inSavings(Customer customer) {
        return transaction.execute(status -> ledger.balance(ledger.openIfMissing(Ledger.OwnerType.CUSTOMER,
                customer.account().userId(), AccountKind.CUSTOMER_SAVINGS, "VND")).ledger());
    }
}
