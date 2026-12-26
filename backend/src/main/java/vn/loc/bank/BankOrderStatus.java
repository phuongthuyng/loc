package vn.loc.bank;

/** The state of an order that a bank has to carry out. Nothing leaves SUCCEEDED or FAILED. */
public enum BankOrderStatus {
    PROCESSING, UNKNOWN, SUCCEEDED, FAILED;

    public boolean isOpen() {
        return this == PROCESSING || this == UNKNOWN;
    }
}
