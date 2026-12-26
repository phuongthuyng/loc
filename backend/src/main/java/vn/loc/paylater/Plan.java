package vn.loc.paylater;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import vn.loc.shared.Money;

/** How the price of an order is spread over months. Paying everything in the first one costs nothing. */
public record Plan(int installments, Money fee, Money total, List<Part> parts) {

    public record Part(int number, LocalDate dueOn, Money principal, Money fee, Money money) {
    }

    static final List<Integer> CHOICES = List.of(1, 3, 6);
    /** Of the order, for every installment. */
    static final BigDecimal FEE_RATE = new BigDecimal("0.01");
    private static final int DAYS_BEFORE_FIRST = 15;

    static Plan of(Money price, int installments, LocalDate boughtOn, int billingDay) {
        LocalDate first = firstDue(boughtOn, billingDay);
        BigDecimal each = price.amount().divide(BigDecimal.valueOf(installments), 0, RoundingMode.DOWN);
        Money fee = fee(price, installments);
        List<Part> parts = new ArrayList<>();
        Money left = price;
        for (int number = 1; number <= installments; number++) {
            // The last one takes what the division left over.
            Money principal = number == installments ? left : new Money(each, price.currency());
            left = left.minus(principal);
            parts.add(new Part(number, first.plusMonths(number - 1), principal, fee, principal.plus(fee)));
        }
        Money fees = new Money(fee.amount().multiply(BigDecimal.valueOf(installments)), price.currency());
        return new Plan(installments, fees, price.plus(fees), parts);
    }

    static Money fee(Money price, int installments) {
        return new Money(installments == 1 ? BigDecimal.ZERO
                : price.amount().multiply(FEE_RATE).setScale(price.amount().scale(), RoundingMode.HALF_UP), price.currency());
    }

    /** Nobody has to pay for something bought last week. */
    static LocalDate firstDue(LocalDate boughtOn, int billingDay) {
        LocalDate due = YearMonth.from(boughtOn).atDay(billingDay);
        while (ChronoUnit.DAYS.between(boughtOn, due) < DAYS_BEFORE_FIRST) {
            due = due.plusMonths(1);
        }
        return due;
    }
}
