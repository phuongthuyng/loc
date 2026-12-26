package vn.loc.ledger;

/** What Lộc owes is CREDIT by nature, what Lộc owns or is owed is DEBIT. */
public enum AccountKind {
    CUSTOMER_MAIN(Side.CREDIT),
    /** All term deposits of a customer together. */
    CUSTOMER_SAVINGS(Side.CREDIT),
    /** All jars of a customer together. */
    CUSTOMER_JARS(Side.CREDIT),
    /** Money a customer has set aside for small daily payments. */
    CUSTOMER_WALLET(Side.CREDIT),
    /** What a customer owes for shopping that was paid later. */
    CUSTOMER_LOAN(Side.DEBIT),
    MERCHANT_WALLET(Side.CREDIT),
    /** Owed to the card network for payments it has already made to shops. */
    CARD_PAYABLE(Side.CREDIT),
    CUSTOMER_PAYABLE(Side.CREDIT),
    FEE_REVENUE(Side.CREDIT),
    INTEREST_EXPENSE(Side.DEBIT),
    /** Discounts and cashback that Lộc pays for. */
    REWARD_EXPENSE(Side.DEBIT),
    BANK_RECEIVABLE(Side.DEBIT),
    BANK_PAYABLE(Side.CREDIT),
    /** Money the bank statement has confirmed. */
    BANK_CASH(Side.DEBIT),
    /** Differences found by reconciliation, until someone has settled them outside the system. */
    SUSPENSE(Side.DEBIT);

    private final Side normalSide;

    AccountKind(Side normalSide) {
        this.normalSide = normalSide;
    }

    Side normalSide() {
        return normalSide;
    }
}
