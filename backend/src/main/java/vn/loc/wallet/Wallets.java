package vn.loc.wallet;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.corebanking.BankAccounts;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Balance;
import vn.loc.ledger.Ledger;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

/** The wallet is a second, separate balance for small daily payments. Money never flows into it by itself. */
@Service
public class Wallets {

    static final Money LIMIT = Money.vnd(20_000_000);

    private final Ledger ledger;
    private final BankAccounts accounts;

    Wallets(Ledger ledger, BankAccounts accounts) {
        this.ledger = ledger;
        this.accounts = accounts;
    }

    /** The ledger account behind a source. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID accountId(UUID userId, PaySource source) {
        return source == PaySource.ACCOUNT ? accounts.ofUser(userId).id()
                : ledger.openIfMissing(Ledger.OwnerType.CUSTOMER, userId, AccountKind.CUSTOMER_WALLET, Money.VND);
    }

    @Transactional
    public Balance balance(UUID userId) {
        return ledger.balance(accountId(userId, PaySource.WALLET));
    }

    /** The caller must hold the lock of the wallet, otherwise two payments could pass together. */
    void requireRoom(UUID walletId, Money incoming, Money onTheWay) {
        if (ledger.balance(walletId).ledger().plus(incoming).plus(onTheWay).amount().compareTo(LIMIT.amount()) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "wallet_full",
                    "A wallet holds at most " + LIMIT.amount().toPlainString());
        }
    }
}
