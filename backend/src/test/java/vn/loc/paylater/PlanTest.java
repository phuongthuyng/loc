package vn.loc.paylater;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import vn.loc.paylater.PayLater.Application;
import vn.loc.shared.Money;

class PlanTest {

    private static final LocalDate BOUGHT = LocalDate.of(2026, 12, 23);

    @Test
    void costsNothingWhenPaidAtOnce() {
        Plan plan = Plan.of(Money.vnd(1_800_000), 1, BOUGHT, 23);
        assertThat(plan.total()).isEqualTo(Money.vnd(1_800_000));
        assertThat(plan.parts()).singleElement().satisfies(p -> assertThat(p.dueOn()).isEqualTo("2027-01-23"));
    }

    @Test
    void addsOnePercentOfTheOrderToEveryInstallment() {
        Plan plan = Plan.of(Money.vnd(1_800_000), 3, BOUGHT, 23);
        assertThat(plan.parts()).extracting(Plan.Part::money).containsOnly(Money.vnd(618_000));
        assertThat(plan.parts()).extracting(Plan.Part::dueOn)
                .containsExactly(LocalDate.of(2027, 1, 23), LocalDate.of(2027, 2, 23), LocalDate.of(2027, 3, 23));
        assertThat(plan.fee()).isEqualTo(Money.vnd(54_000));
        assertThat(Plan.of(Money.vnd(1_800_000), 6, BOUGHT, 23).total()).isEqualTo(Money.vnd(1_908_000));
    }

    @Test
    void losesNothingWhenTheOrderCannotBeDivided() {
        Plan plan = Plan.of(Money.vnd(200_000), 3, BOUGHT, 23);
        assertThat(plan.parts().stream().map(Plan.Part::principal).reduce(Money::plus)).contains(Money.vnd(200_000));
    }

    @Test
    void leavesAtLeastTwoWeeksBeforeTheFirstInstallment() {
        assertThat(Plan.firstDue(LocalDate.of(2027, 1, 8), 23)).isEqualTo("2027-01-23");
        assertThat(Plan.firstDue(LocalDate.of(2027, 1, 9), 23)).isEqualTo("2027-02-23");
    }

    @Test
    void grantsAThirdOfTheFreeIncome() {
        assertThat(PayLater.limit(new Application("x", Money.vnd(18_500_000), Money.vnd(0)))).isEqualTo(6_000_000);
        assertThat(PayLater.limit(new Application("x", Money.vnd(18_500_000), Money.vnd(9_000_000)))).isEqualTo(3_000_000);
        assertThat(PayLater.limit(new Application("x", Money.vnd(5_000_000), Money.vnd(9_000_000)))).isZero();
        assertThat(PayLater.limit(new Application("x", Money.vnd(900_000_000), Money.vnd(0)))).isEqualTo(30_000_000);
    }
}
