package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.shared.Money;

/** What a shop is paid for one day. */
record Settlement(UUID id, UUID merchantId, LocalDate periodDate, SettlementStatus status, BigDecimal gross, BigDecimal fee,
        BigDecimal refund, BigDecimal adjustment, BigDecimal net, String currency, String reference, String toBank,
        String toAccountNo, String toName, String failureCode, int retryCount, OffsetDateTime sentAt, OffsetDateTime paidAt,
        OffsetDateTime createdAt) {

    enum SourceType {
        PAYMENT, REFUND, ADJUSTMENT
    }

    /** @param amount always positive, except for an adjustment that takes money away */
    record Entry(SourceType type, UUID id, BigDecimal amount, BigDecimal fee) {
    }

    /** @param orderCode the order of a payment or refund */
    record Item(SourceType sourceType, String orderCode, String reason, BigDecimal amount, BigDecimal fee) {
    }

    record Change(SettlementStatus fromStatus, SettlementStatus toStatus, String reference, String reason, String staffName,
            OffsetDateTime createdAt) {
    }

    Money money() {
        return new Money(net, currency);
    }
}
