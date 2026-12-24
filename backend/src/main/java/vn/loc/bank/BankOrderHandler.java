package vn.loc.bank;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

/**
 * Implemented by each module that sends orders to the bank. This module takes care of sending, callbacks and asking
 * again; the handler decides what an answer means for its own record and for the ledger.
 */
public interface BankOrderHandler {

    String PROCESSING = "PROCESSING";
    String UNKNOWN = "UNKNOWN";
    /** The bank did not know the order, so it is being sent again. */
    String RETRYING = "RETRYING";

    enum Outcome {
        APPLIED, IGNORED,
        /** Money arrived that nothing was waiting for. It is booked as owed to the payer. */
        SURPLUS,
        /** The bank contradicts a final result. Nothing changes until people have looked at it. */
        NEEDS_REVIEW
    }

    BankOrder.Kind kind();

    /** The outbox event that asks for an order to be sent. */
    String requestedEvent();

    /** How long an order may stay in each open status before the bank is asked. */
    Map<String, Duration> patience();

    BankOrder order(UUID id);

    /**
     * Runs inside a transaction and must lock the record first, because the first answer, a callback and a later check
     * can arrive at the same time.
     */
    Outcome apply(UUID id, BankReply reply, Source source);

    /** The bank statement shows the order with the right amount. */
    default void matched(UUID id) {
    }

    enum Source {
        BANK_REPLY, BANK_CALLBACK, BANK_CHECK, BANK_STATEMENT, TIMEOUT
    }
}
