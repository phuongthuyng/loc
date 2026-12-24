package vn.loc.savings;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import vn.loc.IntegrationTest;
import vn.loc.ledger.LedgerCheck;
import vn.loc.shared.Money;

class JarTest extends IntegrationTest {

    @Autowired
    private Jars jars;
    @Autowired
    private LedgerCheck check;

    @Test
    void moneyGoesInAndComesBack() {
        var customer = customerWith(1_000_000);
        var stranger = customerWith(0);
        String jar = create(customer, "\"roundUp\": false");

        assertThat(move(customer, jar, "deposits", 600_000).body().path("percent").asInt()).isEqualTo(60);
        assertThat(move(customer, jar, "deposits", 400_001).text("code")).isEqualTo("insufficient_funds");
        assertThat(move(customer, jar, "withdrawals", 600_001).text("code")).isEqualTo("insufficient_funds");
        assertThat(move(stranger, jar, "withdrawals", 1_000).text("code")).isEqualTo("jar_not_found");
        move(customer, jar, "withdrawals", 100_000);
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(500_000));

        call(http(customer), HttpMethod.DELETE, "/api/v1/jars/" + jar, null);
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(1_000_000));
        assertThat(move(customer, jar, "deposits", 1_000).text("code")).isEqualTo("jar_closed");
        assertThat(get(http(customer), "/api/v1/jars").body().size()).isZero();
        assertThat(check.accountsOutOfBalance()).isEmpty();
    }

    @Test
    void withdrawalsAtOnceNeverEmptyTheOtherJar() throws Exception {
        var customer = customerWith(1_000_000);
        String jar = create(customer, "\"roundUp\": false");
        String other = create(customer, "\"roundUp\": false");
        move(customer, jar, "deposits", 500_000);
        move(customer, other, "deposits", 500_000);

        List<Answer> answers = atOnce(IntStream.range(0, 20).<Callable<Answer>>mapToObj(i ->
                () -> move(customer, jar, "withdrawals", 100_000)).toList());

        assertThat(answers).filteredOn(a -> a.status().is2xxSuccessful()).hasSize(5);
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(500_000));
        assertThat(balanceOf(other)).isEqualByComparingTo("500000");
    }

    @Test
    void monthlyPaymentStopsAtTheGoal() {
        var customer = customerWith(5_000_000);
        UUID jar = UUID.fromString(create(customer, "\"monthlyAmount\": 700000, \"monthlyDay\": 1, \"roundUp\": false"));
        LocalDate first = nextDeposit(jar);

        jars.payMonthly(jar, first.minusDays(1));
        assertThat(balanceOf(jar.toString())).isEqualByComparingTo("0");
        jars.payMonthly(jar, first);
        jars.payMonthly(jar, first);
        assertThat(balanceOf(jar.toString())).as("once a month").isEqualByComparingTo("700000");
        jars.payMonthly(jar, first.plusMonths(1));
        jars.payMonthly(jar, first.plusMonths(2));

        assertThat(balanceOf(jar.toString())).as("the goal is one million").isEqualByComparingTo("1000000");
        assertThat(nextDeposit(jar)).isEqualTo(first.plusMonths(3));
    }

    @Test
    void monthlyPaymentWithoutMoneyIsTriedThreeTimes() {
        var customer = customerWith(0);
        UUID jar = UUID.fromString(create(customer, "\"monthlyAmount\": 700000, \"monthlyDay\": 1, \"roundUp\": false"));
        LocalDate first = nextDeposit(jar);

        jars.payMonthly(jar, first);
        assertThat(nextDeposit(jar)).isEqualTo(first.plusDays(1));
        jars.payMonthly(jar, first.plusDays(1));
        jars.payMonthly(jar, first.plusDays(2));

        assertThat(nextDeposit(jar)).isEqualTo(first.plusMonths(1));
    }

    @Test
    void onlyOneJarCollectsTheLooseChange() {
        var customer = customerWith(100_000);
        String first = create(customer, "\"roundUp\": true");
        String second = create(customer, "\"roundUp\": true");
        UUID event = UUID.randomUUID();

        jars.roundUp(event, customer.account().userId(), Money.vnd(59_000));
        jars.roundUp(event, customer.account().userId(), Money.vnd(59_000));
        jars.roundUp(UUID.randomUUID(), customer.account().userId(), Money.vnd(60_000));

        assertThat(balanceOf(first)).isEqualByComparingTo("0");
        assertThat(balanceOf(second)).as("59,000 is rounded up to 60,000, once").isEqualByComparingTo("1000");
        assertThat(balance(customer).ledger()).isEqualTo(Money.vnd(99_000));
    }

    @Test
    void impossiblePlansAreRefused() {
        var customer = customerWith(0);

        assertThat(post(http(customer), "/api/v1/jars", "{\"name\": \"Đi Đà Lạt\", \"target\": 1000000, \"monthlyDay\": 5}")
                .text("code")).isEqualTo("monthly_payment_incomplete");
        assertThat(post(http(customer), "/api/v1/jars",
                "{\"name\": \"Đi Đà Lạt\", \"target\": 1000000, \"targetDate\": \"+999999999-01-01\"}").text("code"))
                .isEqualTo("target_date_too_far");
    }

    private String create(Customer customer, String rest) {
        return post(http(customer), "/api/v1/jars", "{\"name\": \"Đi Đà Lạt\", \"target\": 1000000, " + rest + "}").text("id");
    }

    private Answer move(Customer customer, String jar, String what, long amount) {
        return post(http(customer), "/api/v1/jars/" + jar + "/" + what, "{\"amount\": " + amount + "}");
    }

    private BigDecimal balanceOf(String jar) {
        return jdbc.sql("SELECT balance FROM jars WHERE id = :id").param("id", UUID.fromString(jar)).query(BigDecimal.class).single();
    }

    private LocalDate nextDeposit(UUID jar) {
        return jdbc.sql("SELECT next_deposit_on FROM jars WHERE id = :id").param("id", jar).query(LocalDate.class).single();
    }
}
