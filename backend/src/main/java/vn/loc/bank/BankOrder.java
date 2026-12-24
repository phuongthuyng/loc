package vn.loc.bank;

import vn.loc.shared.Money;

/**
 * An instruction for the bank.
 *
 * @param reference         our own code; the bank treats a repeated one as the same order
 * @param originalReference the payment a refund belongs to, so the bank knows whom to pay back
 */
public record BankOrder(
        Kind kind, String reference, Money money, String toBank, String toAccountNo, String toName, String originalReference) {

    /** Every kind has its own table with the columns reference, status, check_count, next_check_at and updated_at. */
    public enum Kind {
        TRANSACTION("transactions", "/transfers"),
        PAYMENT_ATTEMPT("payment_attempts", "/collections"),
        REFUND("refunds", "/refunds");

        final String table;
        final String path;

        Kind(String table, String path) {
            this.table = table;
            this.path = path;
        }
    }

    public static BankOrder transfer(String reference, Money money, String toBank, String toAccountNo, String toName) {
        return new BankOrder(Kind.TRANSACTION, reference, money, toBank, toAccountNo, toName, null);
    }

    /** Asks the bank to collect money from whoever scans the QR code. */
    public static BankOrder collection(String reference, Money money) {
        return new BankOrder(Kind.PAYMENT_ATTEMPT, reference, money, null, null, null, null);
    }

    public static BankOrder refund(String reference, Money money, String originalReference) {
        return new BankOrder(Kind.REFUND, reference, money, null, null, null, originalReference);
    }
}
