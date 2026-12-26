package vn.loc.wallet;

import static vn.loc.wallet.WalletOrderStore.Table.wallet_withdrawals;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler;
import vn.loc.bank.BankOrderStatus;
import vn.loc.bank.BankReply;
import vn.loc.corebanking.BankAccounts;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;

/** Sends money to a linked bank. It is held in the wallet until that bank has it. */
@Service
class WalletWithdrawals implements BankOrderHandler {

    private static final String PURPOSE = "WITHDRAWAL";
    private static final Logger log = LoggerFactory.getLogger(WalletWithdrawals.class);

    private final WalletOrderStore orders;
    private final LinkedBanks banks;
    private final BankAccounts accounts;
    private final Wallets wallets;
    private final Ledger ledger;
    private final WalletEvents events;
    private final WalletProperties properties;

    WalletWithdrawals(WalletOrderStore orders, LinkedBanks banks, BankAccounts accounts, Wallets wallets, Ledger ledger,
            WalletEvents events, WalletProperties properties) {
        this.orders = orders;
        this.banks = banks;
        this.accounts = accounts;
        this.wallets = wallets;
        this.ledger = ledger;
        this.events = events;
        this.properties = properties;
    }

    static Reference reference(WalletOrder order) {
        return new Reference(Reference.Type.WALLET_WITHDRAWAL, order.id());
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.WALLET_WITHDRAWAL;
    }

    @Override
    public String requestedEvent() {
        return WalletEvents.WITHDRAWAL_REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(PROCESSING, properties.answerTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        WalletOrder order = orders.get(wallet_withdrawals, id);
        LinkedBank bank = banks.get(order.linkedBankId());
        return BankOrder.withdrawal(order.reference(), order.money(), bank.bank(), bank.accountNo(),
                accounts.ofUser(order.userId()).ownerName());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        WalletOrder order = orders.getForUpdate(wallet_withdrawals, id);
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(order);
            case REJECTED -> fail(order, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode());
            case NO_ANSWER -> order.status() == BankOrderStatus.PROCESSING
                    ? move(order, BankOrderStatus.UNKNOWN, null) : Outcome.IGNORED;
            case ACCEPTED, NOT_FOUND -> Outcome.IGNORED;
        };
    }

    private Outcome succeed(WalletOrder order) {
        if (!order.status().isOpen()) {
            return order.status() == BankOrderStatus.FAILED ? needsReview(order, "SUCCEEDED") : Outcome.IGNORED;
        }
        ledger.capture(reference(order), PURPOSE, List.of(
                Posting.debit(wallets.accountId(order.userId(), PaySource.WALLET), order.money()),
                Posting.credit(ledger.systemAccount(AccountKind.BANK_PAYABLE, order.currency()), order.money())));
        events.publish(WalletEvents.WITHDRAWAL_SUCCEEDED, order.id());
        return move(order, BankOrderStatus.SUCCEEDED, null);
    }

    private Outcome fail(WalletOrder order, String failureCode) {
        if (!order.status().isOpen()) {
            return order.status() == BankOrderStatus.SUCCEEDED ? needsReview(order, "REJECTED") : Outcome.IGNORED;
        }
        ledger.release(reference(order));
        events.publish(WalletEvents.WITHDRAWAL_FAILED, order.id());
        return move(order, BankOrderStatus.FAILED, failureCode);
    }

    private Outcome move(WalletOrder order, BankOrderStatus to, String failureCode) {
        orders.move(wallet_withdrawals, order.id(), to, failureCode);
        return Outcome.APPLIED;
    }

    private static Outcome needsReview(WalletOrder order, String bankSays) {
        log.error("Withdrawal {} is {} but the bank says {}", order.reference(), order.status(), bankSays);
        return Outcome.NEEDS_REVIEW;
    }
}
