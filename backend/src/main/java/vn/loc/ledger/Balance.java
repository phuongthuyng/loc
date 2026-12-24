package vn.loc.ledger;

import vn.loc.shared.Money;

public record Balance(Money ledger, Money reserved) {

    public Money available() {
        return ledger.minus(reserved);
    }
}
