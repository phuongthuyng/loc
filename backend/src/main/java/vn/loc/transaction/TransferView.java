package vn.loc.transaction;

import java.time.Instant;
import java.util.UUID;
import vn.loc.shared.Money;

record TransferView(
        UUID id, String reference, TransactionStatus status, String toBank, String toAccountNo, String toName, String note,
        Money money, String failureCode, Instant createdAt) {

    static TransferView of(Transaction t) {
        return new TransferView(t.id(), t.reference(), t.status(), t.toBank(), t.toAccountNo(), t.toName(), t.note(),
                t.money(), t.failureCode(), t.createdAt());
    }
}
