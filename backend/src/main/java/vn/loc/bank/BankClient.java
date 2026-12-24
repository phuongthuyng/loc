package vn.loc.bank;

interface BankClient {

    BankReply submit(BankOrder order);

    BankReply query(BankOrder order);
}
