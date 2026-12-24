package vn.loc.savings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import vn.loc.shared.Money;

/** One term of a savings book. When it renews, the next term is a new deposit. */
record Deposit(UUID id, UUID userId, BigDecimal principal, String currency, int termMonths, BigDecimal rate, LocalDate openedOn,
        LocalDate maturesOn, boolean renews, Status status, BigDecimal interestPaid, LocalDate closedOn, UUID renewedFrom) {

    enum Status {
        OPEN, PAID_OUT, RENEWED, CLOSED_EARLY
    }

    Money money() {
        return new Money(principal, currency);
    }

    Money interestAtMaturity() {
        return Interest.of(money(), rate, openedOn, maturesOn);
    }

    /** For the customer to watch it grow. It is only paid when the term ends. */
    Money interestUntil(LocalDate day) {
        return Interest.of(money(), rate, openedOn, day.isBefore(maturesOn) ? day : maturesOn);
    }
}
