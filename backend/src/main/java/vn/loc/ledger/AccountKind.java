package vn.loc.ledger;

/** What Lộc owes is CREDIT by nature, what Lộc owns or is owed is DEBIT. */
public enum AccountKind {
    CUSTOMER_MAIN(Side.CREDIT),
    MERCHANT_WALLET(Side.CREDIT),
    /** Owed to the card network for payments it has already made to shops. */
    CARD_PAYABLE(Side.CREDIT),
    CUSTOMER_PAYABLE(Side.CREDIT),
    FEE_REVENUE(Side.CREDIT),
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
