package vn.loc.wallet;

import static vn.loc.wallet.WalletOrderStore.Table.wallet_top_ups;
import static vn.loc.wallet.WalletOrderStore.Table.wallet_withdrawals;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrderStatus;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

/** Everything a customer can do with the money in the wallet, except paying. */
@Service
public class WalletMoves {

    enum Kind {
        FROM_ACCOUNT, TO_ACCOUNT, TO_WALLET, FROM_BANK, TO_BANK
    }

    /** What the customer sees of a move, whether Lộc or another bank makes it. */
    record View(UUID id, Kind kind, Money money, String reference, BankOrderStatus status, String failureCode, String bank,
            String accountNo, String toName, String toPhone, String note, OffsetDateTime createdAt) {
    }

    /** Money that went from one wallet to another. */
    public record Sent(UUID id, UUID fromUserId, String fromName, UUID toUserId, String toName, Money money, OffsetDateTime at) {
    }

    /** A top-up from another bank, or a withdrawal to one. */
    public record BankMove(UUID id, UUID userId, String bank, Money money) {
    }

    private record Row(UUID id, UUID userId, Kind kind, UUID toUserId, BigDecimal amount, String currency, String reference,
            String note, OffsetDateTime createdAt) {

        Money money() {
            return new Money(amount, currency);
        }
    }

    private final JdbcClient jdbc;
    private final Wallets wallets;
    private final LinkedBanks banks;
    private final WalletOrderStore orders;
    private final BankAccounts accounts;
    private final Ledger ledger;
    private final WalletEvents events;
    private final Idempotency idempotency;

    WalletMoves(JdbcClient jdbc, Wallets wallets, LinkedBanks banks, WalletOrderStore orders, BankAccounts accounts, Ledger ledger,
            WalletEvents events, Idempotency idempotency) {
        this.jdbc = jdbc;
        this.wallets = wallets;
        this.banks = banks;
        this.orders = orders;
        this.accounts = accounts;
        this.ledger = ledger;
        this.events = events;
        this.idempotency = idempotency;
    }

    /** @param bankId null to take the money from the Lộc account */
    @Transactional
    public View topUp(UUID userId, String key, UUID bankId, Money money) {
        record Request(UUID bankId, Money money) {
        }
        return idempotency.run(userId, "POST /wallet/top-ups", key, new Request(bankId, money), View.class, () -> {
            UUID wallet = wallets.accountId(userId, PaySource.WALLET);
            if (bankId == null) {
                return move(userId, Kind.FROM_ACCOUNT, accounts.ofUser(userId).id(), wallet, null, money, null);
            }
            LinkedBank bank = banks.requireActive(userId, bankId);
            ledger.lock(List.of(wallet));
            wallets.requireRoom(wallet, money, orders.onTheWay(userId));
            WalletOrder order = orders.insert(wallet_top_ups, userId, bank.id(), money);
            events.publish(WalletEvents.TOP_UP_REQUESTED, order.id());
            return view(order, Kind.FROM_BANK);
        });
    }

    /** @param bankId null to put the money back on the Lộc account */
    @Transactional
    public View withdraw(UUID userId, String key, UUID bankId, Money money) {
        record Request(UUID bankId, Money money) {
        }
        return idempotency.run(userId, "POST /wallet/withdrawals", key, new Request(bankId, money), View.class, () -> {
            UUID wallet = wallets.accountId(userId, PaySource.WALLET);
            if (bankId == null) {
                return move(userId, Kind.TO_ACCOUNT, wallet, accounts.ofUser(userId).id(), null, money, null);
            }
            WalletOrder order = orders.insert(wallet_withdrawals, userId, banks.requireActive(userId, bankId).id(), money);
            if (!ledger.tryHold(WalletWithdrawals.reference(order), wallet, money)) {
                throw notEnough();
            }
            events.publish(WalletEvents.WITHDRAWAL_REQUESTED, order.id());
            return view(order, Kind.TO_BANK);
        });
    }

    @Transactional
    public View send(UUID userId, String key, String phone, Money money, String note) {
        record Request(String phone, Money money, String note) {
        }
        return idempotency.run(userId, "POST /wallet/transfers", key, new Request(phone, money, note), View.class, () -> {
            UUID receiver = receiver(userId, phone).userId();
            View sent = move(userId, Kind.TO_WALLET, wallets.accountId(userId, PaySource.WALLET),
                    wallets.accountId(receiver, PaySource.WALLET), receiver, money, note);
            events.publish(WalletEvents.SENT, sent.id());
            return sent;
        });
    }

    /** Pays another customer for something outside this module, from wallet to wallet or from account to account. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void pay(Reference reference, UUID fromUserId, UUID toUserId, PaySource source, Money money) {
        UUID from = wallets.accountId(fromUserId, source);
        UUID to = wallets.accountId(toUserId, source);
        ledger.lock(List.of(from, to));
        if (source == PaySource.WALLET) {
            wallets.requireRoom(to, money, orders.onTheWay(toUserId));
        }
        if (!ledger.tryPost(reference, reference.type().name(), List.of(Posting.debit(from, money), Posting.credit(to, money)))) {
            throw notEnough();
        }
    }

    BankAccount receiver(UUID userId, String phone) {
        BankAccount receiver = accounts.byNumber(phone).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "wallet_not_found", "This phone number has no wallet"));
        if (receiver.userId().equals(userId)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "same_account", "This is your own wallet");
        }
        return receiver;
    }

    Optional<View> find(UUID userId, UUID id) {
        return row(id).filter(r -> r.userId().equals(userId)).map(this::view)
                .or(() -> orders.find(wallet_top_ups, id).filter(o -> o.userId().equals(userId)).map(o -> view(o, Kind.FROM_BANK)))
                .or(() -> orders.find(wallet_withdrawals, id).filter(o -> o.userId().equals(userId)).map(o -> view(o, Kind.TO_BANK)));
    }

    public Optional<Sent> sent(UUID id) {
        return row(id).filter(r -> r.kind() == Kind.TO_WALLET).map(r -> new Sent(r.id(), r.userId(),
                accounts.ofUser(r.userId()).ownerName(), r.toUserId(), accounts.ofUser(r.toUserId()).ownerName(), r.money(),
                r.createdAt()));
    }

    public Optional<BankMove> bankMove(UUID id) {
        return orders.find(wallet_top_ups, id).or(() -> orders.find(wallet_withdrawals, id))
                .map(o -> new BankMove(o.id(), o.userId(), banks.get(o.linkedBankId()).bank(), o.money()));
    }

    private View move(UUID userId, Kind kind, UUID from, UUID to, UUID receiver, Money money, String note) {
        ledger.lock(List.of(from, to));
        if (kind != Kind.TO_ACCOUNT) {
            wallets.requireRoom(to, money, orders.onTheWay(receiver == null ? userId : receiver));
        }
        UUID id = UUID.randomUUID();
        if (!ledger.tryPost(new Reference(Reference.Type.WALLET_MOVE, id), kind.name(),
                List.of(Posting.debit(from, money), Posting.credit(to, money)))) {
            throw notEnough();
        }
        jdbc.sql("""
                INSERT INTO wallet_moves (id, user_id, kind, to_user_id, amount, currency, reference, note)
                VALUES (:id, :user, :kind, :to, :amount, :currency, :reference, :note)""")
                .param("id", id).param("user", userId).param("kind", kind.name()).param("to", receiver)
                .param("amount", money.amount()).param("currency", money.currency())
                .param("reference", Crypto.newReference("VI")).param("note", note).update();
        return view(row(id).orElseThrow());
    }

    private Optional<Row> row(UUID id) {
        return jdbc.sql("SELECT * FROM wallet_moves WHERE id = :id").param("id", id).query(Row.class).optional();
    }

    private View view(Row r) {
        BankAccount to = r.toUserId() == null ? null : accounts.ofUser(r.toUserId());
        return new View(r.id(), r.kind(), r.money(), r.reference(), BankOrderStatus.SUCCEEDED, null, null, null,
                to == null ? null : to.ownerName(), to == null ? null : to.accountNo(), r.note(), r.createdAt());
    }

    private View view(WalletOrder o, Kind kind) {
        LinkedBank bank = banks.get(o.linkedBankId());
        return new View(o.id(), kind, o.money(), o.reference(), o.status(), o.failureCode(), bank.bank(), bank.accountNo(), null,
                null, null, o.createdAt());
    }

    private static ApiException notEnough() {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds", "There is not enough available money");
    }
}
