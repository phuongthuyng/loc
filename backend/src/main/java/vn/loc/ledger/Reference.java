package vn.loc.ledger;

import java.util.UUID;

/** The business record a hold or a journal entry belongs to. */
public record Reference(Type type, UUID id) {

    public enum Type {
        TRANSACTION, DEPOSIT, PAYMENT_ATTEMPT, REFUND, SETTLEMENT, ADJUSTMENT, RECONCILIATION_ITEM, CARD_PAYMENT, CARD_REFUND, SAVINGS_DEPOSIT, JAR_MOVE,
        WALLET_MOVE, WALLET_TOP_UP, WALLET_WITHDRAWAL, SERVICE_PAYMENT, CASHBACK, GROUP_PAYMENT, PAY_LATER_PAYMENT
    }
}
