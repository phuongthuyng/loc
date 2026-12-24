package vn.loc.savings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import vn.loc.shared.Money;

/** Simple interest on the days that have passed, with 365 days in a year. */
final class Interest {

    /** What a deposit earns when it is closed before its term ends. */
    static final BigDecimal EARLY_RATE = new BigDecimal("0.001");
    private static final BigDecimal DAYS_IN_YEAR = new BigDecimal(365);

    private Interest() {
    }

    static Money of(Money principal, BigDecimal rate, LocalDate from, LocalDate to) {
        BigDecimal days = BigDecimal.valueOf(Math.max(0, ChronoUnit.DAYS.between(from, to)));
        BigDecimal interest = principal.amount().multiply(rate).multiply(days)
                .divide(DAYS_IN_YEAR, principal.amount().scale(), RoundingMode.HALF_UP);
        return new Money(interest, principal.currency());
    }
}
