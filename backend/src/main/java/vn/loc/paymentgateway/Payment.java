package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.shared.Money;

record Payment(UUID id, UUID merchantId, String orderCode, String description, BigDecimal amount, String currency,
        String returnUrl, Status status, BigDecimal feeAmount, OffsetDateTime expiresAt, OffsetDateTime paidAt,
        OffsetDateTime createdAt) {

    /** Refunds never change it. They have their own records. */
    enum Status {
        PENDING, SUCCEEDED, EXPIRED
    }

    Money money() {
        return new Money(amount, currency);
    }

    boolean isOver() {
        return status == Status.EXPIRED || status == Status.PENDING && expiresAt.isBefore(OffsetDateTime.now());
    }
}
