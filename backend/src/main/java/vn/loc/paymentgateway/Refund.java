package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.bank.BankOrderStatus;
import vn.loc.shared.Money;

record Refund(UUID id, UUID paymentId, String reference, BigDecimal amount, String currency, String reason,
        BankOrderStatus status, String failureCode, OffsetDateTime createdAt) {

    Money money() {
        return new Money(amount, currency);
    }
}
