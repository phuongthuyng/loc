package vn.loc.weborder;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.shared.Money;

/**
 * @param toName     the receiver, or the shop of an order
 * @param paymentId  only for the order of a shop
 * @param installments only for an order that is paid later
 * @param transferId only after a transfer was approved
 */
record WebOrder(UUID id, @JsonIgnore UUID userId, Kind kind, String browser, String toBank, String toAccountNo, String toName,
        String note, String orderCode, String paymentId, Integer installments, Money money, Status status, UUID transferId, OffsetDateTime createdAt,
        OffsetDateTime expiresAt) {

    enum Kind {
        TRANSFER, PAYMENT
    }

    enum Status {
        WAITING, APPROVED, DECLINED, CANCELLED, EXPIRED
    }
}
