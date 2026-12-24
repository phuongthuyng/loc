package vn.loc.transaction;

import java.time.Instant;
import java.util.UUID;
import vn.loc.shared.Money;

record Transaction(
        UUID id, UUID userId, UUID fromAccountId, UUID toAccountId, String reference, Type type, TransactionStatus status,
        String toBank, String toAccountNo, String toName, String note, Money money, String failureCode, Instant createdAt) {

    enum Type {
        INTERNAL_TRANSFER, BANK_TRANSFER
    }
}
