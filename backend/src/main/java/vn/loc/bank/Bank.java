package vn.loc.bank;

import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

/** Questions to the bank, asked outside a database transaction. */
@Service
public class Bank {

    private final BankClient client;
    private final BankOrders orders;

    Bank(BankClient client, BankOrders orders) {
        this.client = client;
        this.orders = orders;
    }

    public List<StatementLine> statement(LocalDate date) {
        return client.statement(date);
    }

    /** Asks for the result of an order. One the bank does not know is sent again with the same reference. */
    public BankReply.Result ask(BankOrders.Found found) {
        BankOrder order = found.handler().order(found.id());
        BankReply reply = client.query(order);
        orders.apply(found.handler(), found.id(), reply, BankOrderHandler.Source.BANK_CHECK);
        if (reply.result() == BankReply.Result.NOT_FOUND && orders.canBeSentAgain(found)) {
            orders.apply(found.handler(), found.id(), client.submit(order), BankOrderHandler.Source.BANK_REPLY);
        }
        return reply.result();
    }
}
