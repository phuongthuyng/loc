package vn.loc.paymentgateway;

import java.util.Set;

/** APPROVED only lasts until the money is on hold, in the same transaction. */
enum SettlementStatus {
    CALCULATED, HELD, APPROVED, PROCESSING, UNKNOWN, RETRYING, PAID, FAILED, CANCELLED;

    /** Everything not listed here is blocked. Once the bank has the order it can no longer be cancelled. */
    private Set<SettlementStatus> next() {
        return switch (this) {
            case CALCULATED -> Set.of(APPROVED, HELD, CANCELLED);
            case HELD -> Set.of(APPROVED, CANCELLED);
            case APPROVED -> Set.of(PROCESSING, CANCELLED);
            case PROCESSING -> Set.of(PAID, UNKNOWN, FAILED);
            case UNKNOWN -> Set.of(PAID, RETRYING, FAILED);
            case RETRYING -> Set.of(PROCESSING, PAID, UNKNOWN, FAILED);
            case FAILED -> Set.of(APPROVED);
            case PAID, CANCELLED -> Set.of();
        };
    }

    boolean canMoveTo(SettlementStatus target) {
        return next().contains(target);
    }

    /** The bank has the order and the money is on hold. */
    boolean isOpen() {
        return this == PROCESSING || this == UNKNOWN || this == RETRYING;
    }
}
