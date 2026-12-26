package vn.loc.bank;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

interface BankClient {

    BankReply submit(BankOrder order);

    BankReply query(BankOrder order);

    /** The name on an account, empty when the bank has no such account. Throws when the bank cannot be reached. */
    Optional<String> ownerName(String bank, String accountNo);

    /** Throws when the bank cannot be reached, like the two methods below. */
    BankLinks.Answer startLink(String bank, String accountNo, String ownerName);

    boolean confirmLink(String reference, String code);

    String linkCode(String reference);

    /** Everything the bank booked on a day in Vietnam. Throws when the bank cannot be reached. */
    List<StatementLine> statement(LocalDate date);
}
