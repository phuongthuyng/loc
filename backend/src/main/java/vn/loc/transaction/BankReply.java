package vn.loc.transaction;

/**
 * What the bank told us about one transfer. {@code NO_ANSWER} covers timeouts, broken connections and server errors:
 * the bank may or may not have the transfer. {@code NOT_FOUND} is only given when the bank says so.
 */
record BankReply(Result result, String providerRef, String failureCode) {

    enum Result {
        ACCEPTED, SUCCEEDED, REJECTED, NOT_FOUND, NO_ANSWER
    }

    static BankReply of(Result result) {
        return new BankReply(result, null, null);
    }
}
