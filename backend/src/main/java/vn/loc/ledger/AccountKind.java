package vn.loc.ledger;

/** What Lộc owes is CREDIT by nature, what Lộc owns or is owed is DEBIT. */
public enum AccountKind {
    CUSTOMER_MAIN(Side.CREDIT),
    MERCHANT_WALLET(Side.CREDIT),
    CUSTOMER_PAYABLE(Side.CREDIT),
    FEE_REVENUE(Side.CREDIT),
    BANK_RECEIVABLE(Side.DEBIT),
    BANK_PAYABLE(Side.CREDIT);

    private final Side normalSide;

    AccountKind(Side normalSide) {
        this.normalSide = normalSide;
    }

    Side normalSide() {
        return normalSide;
    }
}
