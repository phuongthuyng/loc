package vn.loc.bank;

import java.time.LocalDate;
import java.util.List;

interface BankClient {

    BankReply submit(BankOrder order);

    BankReply query(BankOrder order);

    /** Everything the bank booked on a day in Vietnam. Throws when the bank cannot be reached. */
    List<StatementLine> statement(LocalDate date);
}
