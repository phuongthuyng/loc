package vn.loc.savings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.UUID;
import vn.loc.shared.Money;

/**
 * Money put aside for a goal. It can be taken back at any time and earns no interest.
 *
 * @param roundUp whether the loose change of every spending goes into this jar
 */
record Jar(UUID id, UUID userId, String name, BigDecimal target, LocalDate targetDate, BigDecimal balance, String currency,
        BigDecimal monthlyAmount, Integer monthlyDay, LocalDate nextDepositOn, int missedTries, boolean roundUp, Status status) {

    enum Status {
        OPEN, CLOSED
    }

    enum MoveKind {
        DEPOSIT, MONTHLY, ROUND_UP, WITHDRAWAL
    }

    record Plan(String name, Money target, LocalDate targetDate, Money monthlyAmount, Integer monthlyDay, boolean roundUp) {
    }

    record Move(UUID id, MoveKind kind, Money money, OffsetDateTime createdAt) {
    }

    boolean isFull() {
        return balance.compareTo(target) >= 0;
    }

    /** The next monthly payment fills the jar no further than its goal. */
    Money nextMonthlyDeposit() {
        return new Money(monthlyAmount.min(target.subtract(balance)), currency);
    }

    /** When the monthly payments alone reach the goal, or null without them. */
    LocalDate fullOn() {
        if (nextDepositOn == null || isFull()) {
            return null;
        }
        int payments = target.subtract(balance).divide(monthlyAmount, 0, RoundingMode.UP).intValueExact();
        return dayIn(YearMonth.from(nextDepositOn).plusMonths(payments - 1L), monthlyDay);
    }

    /** The 31st becomes the last day in a shorter month. */
    static LocalDate dayIn(YearMonth month, int day) {
        return month.atDay(Math.min(day, month.lengthOfMonth()));
    }

    static LocalDate firstDeposit(LocalDate today, int day) {
        LocalDate thisMonth = dayIn(YearMonth.from(today), day);
        return thisMonth.isBefore(today) ? dayIn(YearMonth.from(today).plusMonths(1), day) : thisMonth;
    }
}
