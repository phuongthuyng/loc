package vn.loc.billing;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.bank.BankOrderStatus;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;

/**
 * A bill or a phone top-up that was paid.
 *
 * @param periodId null for a phone top-up
 * @param amount   what the company gets, of which Lộc pays the discount
 */
record ServicePayment(UUID id, UUID userId, UUID periodId, Provider provider, String customerCode, String customerName,
        BigDecimal amount, BigDecimal discount, String currency, PaySource source, UUID payerAccountId, boolean automatic,
        String reference, BankOrderStatus status, String failureCode, OffsetDateTime createdAt) {

    Money money() {
        return new Money(amount, currency);
    }

    Money paid() {
        return new Money(amount.subtract(discount), currency);
    }
}
