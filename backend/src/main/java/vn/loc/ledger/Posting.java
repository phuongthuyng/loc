package vn.loc.ledger;

import java.util.UUID;
import vn.loc.shared.Money;

public record Posting(UUID accountId, Side side, Money money) {

    public static Posting debit(UUID accountId, Money money) {
        return new Posting(accountId, Side.DEBIT, money);
    }

    public static Posting credit(UUID accountId, Money money) {
        return new Posting(accountId, Side.CREDIT, money);
    }
}
