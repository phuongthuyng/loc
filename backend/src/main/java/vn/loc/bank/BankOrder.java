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
        REFUND("refunds", "/refunds"),
        /** Calculated some time before it is sent, so its age is counted from {@code sent_at}. */
        SETTLEMENT("settlements", "/transfers", "sent_at");

        final String table;
        final String path;
        final String sentAt;

        Kind(String table, String path) {
            this(table, path, "created_at");
        }

        Kind(String table, String path, String sentAt) {
            this.table = table;
            this.path = path;
            this.sentAt = sentAt;
        }
    }

    public static BankOrder transfer(String reference, Money money, String toBank, String toAccountNo, String toName) {
        return new BankOrder(Kind.TRANSACTION, reference, money, toBank, toAccountNo, toName, null);
    }

    /** Pays a shop. */
    public static BankOrder payout(String reference, Money money, String toBank, String toAccountNo, String toName) {
        return new BankOrder(Kind.SETTLEMENT, reference, money, toBank, toAccountNo, toName, null);
    }

    /** Asks the bank to collect money from whoever scans the QR code. */
    public static BankOrder collection(String reference, Money money) {
        return new BankOrder(Kind.PAYMENT_ATTEMPT, reference, money, null, null, null, null);
    }

    public static BankOrder refund(String reference, Money money, String originalReference) {
        return new BankOrder(Kind.REFUND, reference, money, null, null, null, originalReference);
    }
}
