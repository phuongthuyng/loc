package vn.loc.ledger;

public enum Side {
    DEBIT, CREDIT;

    Side opposite() {
        return this == DEBIT ? CREDIT : DEBIT;
    }
}
