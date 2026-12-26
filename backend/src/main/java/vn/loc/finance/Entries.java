package vn.loc.finance;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.billing.ServicePayments;
import vn.loc.card.CardPayments;
import vn.loc.corebanking.BankAccounts;
import vn.loc.finance.Entry.Source;
import vn.loc.groups.GroupService;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;
import vn.loc.paymentgateway.ShopPayments;
import vn.loc.shared.ApiException;
import vn.loc.transaction.TransactionStatus;
import vn.loc.transaction.TransferLookup;
import vn.loc.wallet.WalletMoves;

/**
 * Keeps the list of what customers spent and received. An event only says that something changed: the current state is read
 * from the module that owns it, so events may repeat or arrive in any order.
 */
@Service
class Entries {

    static final String RECORDED = "spending.recorded";

    private record Payload(UUID userId, BigDecimal amount, String currency) {
    }

    private final EntryStore entries;
    private final TransferLookup transfers;
    private final ShopPayments shopPayments;
    private final CardPayments cardPayments;
    private final WalletMoves walletMoves;
    private final ServicePayments servicePayments;
    private final GroupService groups;
    private final BankAccounts accounts;
    private final Outbox outbox;

    Entries(EntryStore entries, TransferLookup transfers, ShopPayments shopPayments, CardPayments cardPayments,
            WalletMoves walletMoves, ServicePayments servicePayments, GroupService groups, BankAccounts accounts, Outbox outbox) {
        this.entries = entries;
        this.transfers = transfers;
        this.shopPayments = shopPayments;
        this.cardPayments = cardPayments;
        this.walletMoves = walletMoves;
        this.servicePayments = servicePayments;
        this.groups = groups;
        this.accounts = accounts;
        this.outbox = outbox;
    }

    @Transactional
    public void transferChanged(UUID id) {
        entries.lockSource(id);
        save(Source.TRANSFER, id, transfers.find(id).filter(t -> t.status() == TransactionStatus.SUCCEEDED)
                .map(this::sides).orElse(List.of()));
    }

    private List<Entry> sides(TransferLookup.Summary t) {
        Entry sent = Entry.out(t.userId(), Source.TRANSFER, t.id(), t.toName(), t.money(),
                t.internal() ? Category.TRANSFER : Categories.byName(t.toName()).orElse(Category.TRANSFER), t.createdAt());
        if (!t.internal()) {
            return List.of(sent);
        }
        UUID receiver = accounts.byNumber(t.toAccountNo()).orElseThrow().userId();
        return List.of(sent, Entry.in(receiver, Source.TRANSFER, t.id(), accounts.ofUser(t.userId()).ownerName(), t.money(),
                t.createdAt()));
    }

    @Transactional
    public void shopPaymentChanged(String paymentId) {
        UUID id = ShopPayments.id(paymentId);
        entries.lockSource(id);
        save(Source.SHOP_PAYMENT, id, shopPayments.find(paymentId)
                .map(p -> List.of(Entry.out(p.userId(), Source.SHOP_PAYMENT, p.id(), p.shopName(), p.net(),
                        Categories.byName(p.shopName()).orElse(Category.SHOPPING), p.paidAt())))
                .orElse(List.of()));
    }

    @Transactional
    public void cardPaymentChanged(UUID id) {
        entries.lockSource(id);
        save(Source.CARD_PAYMENT, id, cardPayments.spending(id)
                .map(p -> List.of(Entry.out(p.userId(), Source.CARD_PAYMENT, id, p.merchantName(), p.net(),
                        p.cash() ? Category.CASH : Categories.byCode(p.categoryCode()), p.at().toInstant())))
                .orElse(List.of()));
    }

    @Transactional
    public void walletMoneySent(UUID id) {
        entries.lockSource(id);
        save(Source.WALLET_TRANSFER, id, walletMoves.sent(id)
                .map(s -> List.of(
                        Entry.out(s.fromUserId(), Source.WALLET_TRANSFER, id, s.toName(), s.money(), Category.TRANSFER, s.at().toInstant()),
                        Entry.in(s.toUserId(), Source.WALLET_TRANSFER, id, s.fromName(), s.money(), s.at().toInstant())))
                .orElse(List.of()));
    }

    @Transactional
    public void groupPaid(UUID id) {
        entries.lockSource(id);
        save(Source.GROUP_PAYMENT, id, groups.paid(id)
                .map(p -> List.of(
                        Entry.out(p.fromUserId(), Source.GROUP_PAYMENT, id, p.toName(), p.money(), Category.TRANSFER, p.at().toInstant()),
                        Entry.in(p.toUserId(), Source.GROUP_PAYMENT, id, p.fromName(), p.money(), p.at().toInstant())))
                .orElse(List.of()));
    }

    @Transactional
    public void servicePaid(UUID id) {
        entries.lockSource(id);
        save(Source.SERVICE_PAYMENT, id, servicePayments.paid(id)
                .map(p -> List.of(Entry.out(p.userId(), Source.SERVICE_PAYMENT, id, p.receiver(), p.money(), Category.BILLS, p.at().toInstant())))
                .orElse(List.of()));
    }

    /** No sides are left when the money went back. */
    private void save(Source source, UUID sourceId, List<Entry> sides) {
        if (sides.isEmpty()) {
            entries.delete(source, sourceId);
        }
        for (Entry side : sides) {
            Entry entry = side.category() == null ? side
                    : side.with(entries.remembered(side.userId(), side.counterparty()).orElse(side.category()));
            if (entries.save(entry) && entry.category() != null && entry.category().isSpending()) {
                outbox.append(Topics.SPENDING, RECORDED, entry.id(),
                        new Payload(entry.userId(), entry.money().amount(), entry.money().currency()));
            }
        }
    }

    List<Entry> ofMonth(UUID userId, YearMonth month, Category category) {
        return entries.ofMonth(userId, month, category);
    }

    /** @param remember also use it for the next payments to the same shop or person */
    @Transactional
    public Entry changeCategory(UUID userId, UUID id, Category category, boolean remember) {
        Entry entry = entries.find(id).filter(e -> e.userId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "entry_not_found", "No entry has this id"));
        if (entry.direction() == Entry.Direction.IN) {
            throw new ApiException(HttpStatus.CONFLICT, "entry_is_income", "Money that came in has no category");
        }
        entries.setCategory(id, category);
        if (remember) {
            entries.remember(userId, entry.counterparty(), category);
        }
        return entry.with(category);
    }
}
