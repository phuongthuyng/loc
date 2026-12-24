package vn.loc.reconciliation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.loc.bank.StatementLine.Direction;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.Money;

/** Moves money the statement has confirmed to the bank's cash account. What does not fit goes to the suspense account. */
@Component
class Clearing {

    static final String PURPOSE = "CLEARING";
    private static final String CORRECTION = "CORRECTION";

    private final Ledger ledger;

    Clearing(Ledger ledger) {
        this.ledger = ledger;
    }

    boolean isCleared(Reference order) {
        return ledger.isPosted(order, PURPOSE);
    }

    void clear(BankSide side, UUID orderId, Money booked, Money onStatement) {
        List<Posting> postings = new ArrayList<>();
        if (onStatement.amount().signum() > 0) {
            postings.add(side.direction == Direction.IN ? debit(AccountKind.BANK_CASH, onStatement) : credit(AccountKind.BANK_CASH, onStatement));
        }
        postings.add(side.direction == Direction.IN ? credit(side.account, booked) : debit(side.account, booked));
        Money missing = booked.minus(onStatement);
        if (missing.amount().signum() != 0) {
            boolean debit = (side.direction == Direction.IN) == missing.amount().signum() > 0;
            Money size = new Money(missing.amount().abs(), missing.currency());
            postings.add(debit ? debit(AccountKind.SUSPENSE, size) : credit(AccountKind.SUSPENSE, size));
        }
        ledger.post(side.reference(orderId), PURPOSE, postings);
    }

    /** Books a statement line that belongs to no order. */
    void bookUnexplained(Item item) {
        Money money = item.providerMoney();
        ledger.post(new Reference(Reference.Type.RECONCILIATION_ITEM, item.id()), CORRECTION, item.direction() == Direction.IN
                ? List.of(debit(AccountKind.BANK_CASH, money), credit(AccountKind.SUSPENSE, money))
                : List.of(debit(AccountKind.SUSPENSE, money), credit(AccountKind.BANK_CASH, money)));
    }

    private Posting debit(AccountKind account, Money money) {
        return Posting.debit(ledger.systemAccount(account, money.currency()), money);
    }

    private Posting credit(AccountKind account, Money money) {
        return Posting.credit(ledger.systemAccount(account, money.currency()), money);
    }
}
