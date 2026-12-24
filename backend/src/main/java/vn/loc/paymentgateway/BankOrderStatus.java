package vn.loc.paymentgateway;

/** Used by payment attempts and refunds. Nothing leaves SUCCEEDED or FAILED. */
enum BankOrderStatus {
    PROCESSING, UNKNOWN, SUCCEEDED, FAILED;

    boolean isOpen() {
        return this == PROCESSING || this == UNKNOWN;
    }
}
