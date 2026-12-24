package vn.loc.savings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import vn.loc.shared.Money;

/** @param interest earned so far while the deposit is open, paid afterwards */
record DepositView(UUID id, Money principal, int termMonths, BigDecimal rate, LocalDate openedOn, LocalDate maturesOn,
        long daysLeft, boolean renews, Deposit.Status status, Money interest, Money interestAtMaturity, LocalDate closedOn,
        UUID renewedFrom) {

    static DepositView of(Deposit d, LocalDate today) {
        boolean open = d.status() == Deposit.Status.OPEN;
        return new DepositView(d.id(), d.money(), d.termMonths(), d.rate(), d.openedOn(), d.maturesOn(),
                open ? Math.max(0, ChronoUnit.DAYS.between(today, d.maturesOn())) : 0, d.renews(), d.status(),
                open ? d.interestUntil(today) : new Money(d.interestPaid(), d.currency()), d.interestAtMaturity(), d.closedOn(),
                d.renewedFrom());
    }
}
