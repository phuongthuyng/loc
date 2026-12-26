package vn.loc.wallet;

import static vn.loc.wallet.WalletOrderStore.Table.wallet_top_ups;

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
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;

/** Takes money from a linked bank. The wallet gets it only when that bank says it has paid. */
@Service
class WalletTopUps implements BankOrderHandler {

    private static final String PURPOSE = "TOP_UP";
    private static final Logger log = LoggerFactory.getLogger(WalletTopUps.class);

    private final WalletOrderStore orders;
    private final Wallets wallets;
    private final Ledger ledger;
    private final WalletEvents events;
    private final WalletProperties properties;

    WalletTopUps(WalletOrderStore orders, Wallets wallets, Ledger ledger, WalletEvents events, WalletProperties properties) {
        this.orders = orders;
        this.wallets = wallets;
        this.ledger = ledger;
        this.events = events;
        this.properties = properties;
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.WALLET_TOP_UP;
    }

    @Override
    public String requestedEvent() {
        return WalletEvents.TOP_UP_REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(PROCESSING, properties.answerTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        WalletOrder order = orders.get(wallet_top_ups, id);
        return BankOrder.debit(order.reference(), order.money());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        WalletOrder order = orders.getForUpdate(wallet_top_ups, id);
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(order);
            case REJECTED -> fail(order, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode());
            case NO_ANSWER -> order.status() == BankOrderStatus.PROCESSING
                    ? move(order, BankOrderStatus.UNKNOWN, null) : Outcome.IGNORED;
            case ACCEPTED, NOT_FOUND -> Outcome.IGNORED;
        };
    }

    /** Also after an earlier "no": the money did arrive, and it belongs to the customer. */
    private Outcome succeed(WalletOrder order) {
        if (order.status() == BankOrderStatus.SUCCEEDED) {
            return Outcome.IGNORED;
        }
        ledger.post(new Reference(Reference.Type.WALLET_TOP_UP, order.id()), PURPOSE, List.of(
                Posting.debit(ledger.systemAccount(AccountKind.BANK_RECEIVABLE, order.currency()), order.money()),
                Posting.credit(wallets.accountId(order.userId(), PaySource.WALLET), order.money())));
        events.publish(WalletEvents.TOP_UP_SUCCEEDED, order.id());
        return move(order, BankOrderStatus.SUCCEEDED, null);
    }

    private Outcome fail(WalletOrder order, String failureCode) {
        if (order.status().isOpen()) {
            events.publish(WalletEvents.TOP_UP_FAILED, order.id());
            return move(order, BankOrderStatus.FAILED, failureCode);
        }
        if (order.status() == BankOrderStatus.SUCCEEDED) {
            log.error("Top-up {} is SUCCEEDED but the bank says REJECTED", order.reference());
            return Outcome.NEEDS_REVIEW;
        }
        return Outcome.IGNORED;
    }

    private Outcome move(WalletOrder order, BankOrderStatus to, String failureCode) {
        orders.move(wallet_top_ups, order.id(), to, failureCode);
        return Outcome.APPLIED;
    }
}
