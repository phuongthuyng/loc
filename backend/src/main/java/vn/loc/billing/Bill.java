package vn.loc.billing;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;

/** A customer number at one company, saved so that its new bills show up by themselves. */
record Bill(UUID id, UUID userId, Provider provider, String customerCode, String customerName, boolean reminds,
        PaySource autopaySource, When autopayWhen, BigDecimal autopayMax, LocalDate checkedOn) {

    enum When {
        WHEN_ISSUED, BEFORE_DUE
    }

    /** What the company wants for one month. */
    record Period(UUID id, UUID billId, LocalDate month, BigDecimal amount, String currency, String used, LocalDate dueOn,
            LocalDate issuedOn, Status status) {

        enum Status {
            DUE, PAYING, PAID
        }

        Money money() {
            return new Money(amount, currency);
        }
    }

    boolean paysItself() {
        return autopaySource != null;
    }

    /** There is always one night between the warning and the payment. */
    LocalDate autopayOn(Period period) {
        LocalDate wanted = autopayWhen == When.WHEN_ISSUED ? period.issuedOn().plusDays(1) : period.dueOn().minusDays(3);
        LocalDate earliest = period.issuedOn().plusDays(1);
        return wanted.isBefore(earliest) ? earliest : wanted;
    }
}
