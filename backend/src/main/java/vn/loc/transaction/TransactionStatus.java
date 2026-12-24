package vn.loc.transaction;

import java.util.Set;

public enum TransactionStatus {
    CREATED, PROCESSING, PENDING, UNKNOWN, SUCCEEDED, FAILED, REVERSED;

    /** Everything not listed here is blocked. A timeout leads to UNKNOWN, never to FAILED. */
    private Set<TransactionStatus> next() {
        return switch (this) {
            case CREATED -> Set.of(PROCESSING, FAILED);
            case PROCESSING -> Set.of(PENDING, SUCCEEDED, FAILED, UNKNOWN);
            case PENDING -> Set.of(SUCCEEDED, FAILED, UNKNOWN);
            case UNKNOWN -> Set.of(SUCCEEDED, FAILED);
            case SUCCEEDED -> Set.of(REVERSED);
            case FAILED, REVERSED -> Set.of();
        };
    }

    public boolean canMoveTo(TransactionStatus target) {
        return next().contains(target);
    }

    boolean isOpen() {
        return this == PROCESSING || this == PENDING || this == UNKNOWN;
    }
}
