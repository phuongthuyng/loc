package vn.loc.savings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.UUID;
import vn.loc.shared.Money;

/** @param fullOn when the monthly payments alone reach the goal */
record JarView(UUID id, String name, Money target, LocalDate targetDate, Money balance, int percent, Money monthlyAmount,
        Integer monthlyDay, LocalDate nextDepositOn, LocalDate fullOn, boolean roundUp, Jar.Status status) {

    static JarView of(Jar jar) {
        return new JarView(jar.id(), jar.name(), new Money(jar.target(), jar.currency()), jar.targetDate(),
                new Money(jar.balance(), jar.currency()),
                jar.balance().multiply(new BigDecimal(100)).divide(jar.target(), 0, RoundingMode.DOWN).intValue(),
                jar.monthlyAmount() == null ? null : new Money(jar.monthlyAmount(), jar.currency()), jar.monthlyDay(),
                jar.nextDepositOn(), jar.fullOn(), jar.roundUp(), jar.status());
    }
}
