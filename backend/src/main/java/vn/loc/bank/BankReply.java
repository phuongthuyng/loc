package vn.loc.bank;

/**
 * What the bank told us about one order. {@code NO_ANSWER} covers timeouts, broken connections and server errors:
 * the bank may or may not have the order. {@code NOT_FOUND} is only given when the bank says so.
 */
public record BankReply(Result result, String providerRef, String failureCode) {

    public enum Result {
        ACCEPTED, SUCCEEDED, REJECTED, NOT_FOUND, NO_ANSWER
    }

    public static BankReply of(Result result) {
        return new BankReply(result, null, null);
    }
}
