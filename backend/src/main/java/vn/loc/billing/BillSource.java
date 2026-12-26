package vn.loc.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/** Asks the companies what a customer has to pay. */
public interface BillSource {

    /** @param month the first day of the month the bill is for */
    record Bill(String customerName, LocalDate month, BigDecimal amount, String used, LocalDate dueOn, boolean paid) {
    }

    /** Empty when the company does not know the code. Throws when it cannot be reached. */
    Optional<Bill> find(String provider, String customerCode);
}
