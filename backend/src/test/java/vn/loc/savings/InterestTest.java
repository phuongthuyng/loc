package vn.loc.savings;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import vn.loc.shared.Money;

/** The amounts are the ones on the screens of the design. */
class InterestTest {

    @Test
    void countsTheDaysThatHavePassed() {
        assertThat(interest(20_000_000, "0.056", "2026-08-15", "2026-12-23")).isEqualTo(Money.vnd(398_904));
        assertThat(interest(20_000_000, "0.056", "2026-08-15", "2027-08-15")).isEqualTo(Money.vnd(1_120_000));
        assertThat(interest(10_000_000, "0.052", "2026-12-23", "2027-06-23")).isEqualTo(Money.vnd(259_288));
        assertThat(interest(10_000_000, "0.052", "2026-12-23", "2026-12-23")).isEqualTo(Money.vnd(0));
    }

    @Test
    void monthlyPaymentsReachTheGoal() {
        LocalDate first = Jar.firstDeposit(LocalDate.parse("2026-12-23"), 25);
        Jar bicycle = new Jar(null, null, "Mua xe đạp", new BigDecimal(6_000_000), null, BigDecimal.ZERO, "VND",
                new BigDecimal(1_000_000), 25, first, 0, false, Jar.Status.OPEN);

        assertThat(first).isEqualTo("2026-12-25");
        assertThat(bicycle.fullOn()).isEqualTo("2027-05-25");
    }

    @Test
    void theThirtyFirstBecomesTheLastDayOfAShortMonth() {
        assertThat(Jar.dayIn(YearMonth.of(2027, 2), 31)).isEqualTo("2027-02-28");
        assertThat(Jar.firstDeposit(LocalDate.parse("2027-04-30"), 31)).isEqualTo("2027-04-30");
        assertThat(Jar.firstDeposit(LocalDate.parse("2027-04-30"), 5)).isEqualTo("2027-05-05");
    }

    private static Money interest(long principal, String rate, String from, String to) {
        return Interest.of(Money.vnd(principal), new BigDecimal(rate), LocalDate.parse(from), LocalDate.parse(to));
    }
}
