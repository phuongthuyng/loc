package vn.loc.reconciliation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import vn.loc.bank.BankOrder;
import vn.loc.bank.StatementLine.Direction;
import vn.loc.shared.Money;

/**
 * A statement line, an order, or both when they belong together.
 *
 * @param ledgerAmount   what Lộc's own records say
 * @param providerAmount what the statement says
 */
record Item(UUID id, String referenceType, UUID referenceId, String reference, Direction direction, String currency,
        BigDecimal ledgerAmount, BigDecimal providerAmount, Result result, Resolution resolution, String note,
        OffsetDateTime createdAt, OffsetDateTime resolvedAt) {

    enum Result {
        MATCHED, LEDGER_ONLY, BANK_ONLY, AMOUNT_DIFFERS,
        /** The bank has not said for a day what became of an order, and the statement does not show it. */
        NO_ANSWER
    }

    enum Resolution {
        /** Settled by a later statement or a late answer, without a person. */
        CLEARED_LATER,
        /** Trusts the statement and books the difference on the suspense account. */
        BOOK_DIFFERENCE,
        /** Gives the money of a transfer back to the sender. */
        REVERSE,
        /** Releases the money of an order the bank never carried out. */
        MARK_FAILED
    }

    /** What a person may propose. */
    Set<Resolution> allowed() {
        return switch (result) {
            case MATCHED -> Set.of();
            case LEDGER_ONLY -> BankOrder.Kind.TRANSACTION.name().equals(referenceType)
                    ? Set.of(Resolution.REVERSE, Resolution.BOOK_DIFFERENCE) : Set.of(Resolution.BOOK_DIFFERENCE);
            case BANK_ONLY, AMOUNT_DIFFERS -> Set.of(Resolution.BOOK_DIFFERENCE);
            case NO_ANSWER -> Set.of(Resolution.MARK_FAILED);
        };
    }

    Money ledgerMoney() {
        return new Money(ledgerAmount, currency);
    }

    Money providerMoney() {
        return new Money(providerAmount, currency);
    }
}
