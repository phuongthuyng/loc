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
        SETTLEMENT("settlements", "/transfers", "sent_at"),
        /** Takes money from an account that its owner has linked. */
        WALLET_TOP_UP("wallet_top_ups", "/collections"),
        WALLET_WITHDRAWAL("wallet_withdrawals", "/transfers"),
        /** Pays the company behind a bill. */
        SERVICE_PAYMENT("service_payments", "/transfers");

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

    /** Asks the bank to take money from an account that its owner has linked. */
    public static BankOrder debit(String reference, Money money) {
        return new BankOrder(Kind.WALLET_TOP_UP, reference, money, null, null, null, null);
    }

    public static BankOrder withdrawal(String reference, Money money, String toBank, String toAccountNo, String toName) {
        return new BankOrder(Kind.WALLET_WITHDRAWAL, reference, money, toBank, toAccountNo, toName, null);
    }

    /** @param customerCode what the company knows its customer by */
    public static BankOrder servicePayment(String reference, Money money, String company, String customerCode, String customerName) {
        return new BankOrder(Kind.SERVICE_PAYMENT, reference, money, company, customerCode, customerName, null);
    }

    public static BankOrder refund(String reference, Money money, String originalReference) {
        return new BankOrder(Kind.REFUND, reference, money, null, null, null, originalReference);
    }
}
