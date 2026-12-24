package vn.loc.transaction;

/** Both calls use our own reference, and the bank must treat a repeated reference as the same transfer. */
interface BankClient {

    BankReply submit(Transaction transaction);

    BankReply query(String reference);
}
