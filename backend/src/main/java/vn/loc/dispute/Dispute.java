package vn.loc.dispute;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;

/** A customer's question about one of their transfers. */
record Dispute(UUID id, UUID transactionId, UUID userId, Reason reason, Status status, Outcome outcome, UUID assignedTo,
        OffsetDateTime dueAt, OffsetDateTime createdAt) {

    enum Reason {
        WRONG_RECEIVER, NOT_ME, NOT_RECEIVED, OTHER
    }

    enum Outcome {
        REVERSED, REJECTED
    }

    enum Status {
        OPEN, UNDER_REVIEW, EVIDENCE_REQUIRED, WAITING_APPROVAL, RESOLVED, CLOSED;

        private Set<Status> next() {
            return switch (this) {
                case OPEN -> Set.of(UNDER_REVIEW);
                case UNDER_REVIEW -> Set.of(EVIDENCE_REQUIRED, WAITING_APPROVAL, RESOLVED);
                case EVIDENCE_REQUIRED -> Set.of(UNDER_REVIEW);
                case WAITING_APPROVAL -> Set.of(RESOLVED, UNDER_REVIEW);
                case RESOLVED -> Set.of(CLOSED, UNDER_REVIEW);
                case CLOSED -> Set.of();
            };
        }

        boolean canMoveTo(Status target) {
            return next().contains(target);
        }
    }

    enum Author {
        CUSTOMER, STAFF, SYSTEM
    }

    /**
     * The same question with everything an employee needs to judge it.
     *
     * @param internal both accounts are at Lộc, so the transfer can be reversed
     */
    record Case(UUID id, Reason reason, Status status, Outcome outcome, UUID assignedTo, String assignedToName, UUID userId,
            String userName, String transferReference, String transferStatus, boolean internal, String toBank, String toAccountNo,
            String toName, BigDecimal amount, String currency, OffsetDateTime dueAt, OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
    }

    /** @param status the state of the dispute after this message */
    record Message(Author author, Status status, String text, OffsetDateTime createdAt) {
    }
}
