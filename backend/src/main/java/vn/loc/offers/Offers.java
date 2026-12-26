package vn.loc.offers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;
import vn.loc.wallet.PaySource;
import vn.loc.wallet.Wallets;

/** Vouchers and the money customers get back. Lộc pays for both, never the shop or the company behind a bill. */
@Service
public class Offers {

    static final String CASHBACK_PAID = "cashback.paid";

    public enum Scope {
        BILL, PHONE_TOP_UP, SHOP
    }

    /** @param receiver the shop or company that gets the money */
    public record Purchase(Scope scope, String receiver, Money money, PaySource source) {
    }

    /** Money that was paid into a wallet at the start of a month. */
    public record Payout(UUID id, UUID userId, Money money) {
    }

    enum VoucherStatus {
        USABLE, USED, EXPIRED
    }

    record VoucherView(String code, Scope scope, Voucher.Kind kind, String title, String description, PaySource source,
            Money minPayment, BigDecimal amount, BigDecimal percent, BigDecimal maxAmount, VoucherStatus status, LocalDate validUntil, OffsetDateTime usedAt) {
    }

    record View(Money cashback, LocalDate paidOn, List<VoucherView> vouchers) {
    }

    private record Use(String voucherCode, OffsetDateTime usedAt) {
    }

    private record Owed(UUID userId, BigDecimal amount, String currency) {
    }

    private record Paid(UUID id) {
    }

    private static final String COLUMNS =
            "code, scope, kind, title, description, amount, percent, max_amount, min_payment, source, shops, once_a_month";

    private final JdbcClient jdbc;
    private final Ledger ledger;
    private final Wallets wallets;
    private final Outbox outbox;

    Offers(JdbcClient jdbc, Ledger ledger, Wallets wallets, Outbox outbox) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.wallets = wallets;
        this.outbox = outbox;
    }

    /**
     * Uses a voucher for a payment, in the same transaction as the payment itself.
     *
     * @return what the customer pays less right now, zero for a cashback
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Money use(UUID userId, UUID paymentId, String code, Purchase purchase) {
        Voucher voucher = vouchers().stream().filter(v -> v.code().equals(code)).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "voucher_not_found", "No voucher has this code"));
        if (!voucher.fits(purchase)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "voucher_not_usable", "This voucher does not fit the payment");
        }
        try {
            jdbc.sql("""
                    INSERT INTO voucher_uses (payment_id, user_id, voucher_code, month, once)
                    VALUES (:payment, :user, :code, :month, :once)""")
                    .param("payment", paymentId).param("user", userId).param("code", code).param("month", month())
                    .param("once", voucher.onceAMonth()).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "voucher_used", "This voucher was already used this month");
        }
        Money worth = voucher.worth(purchase.money());
        if (voucher.kind() == Voucher.Kind.CASHBACK) {
            earn(userId, paymentId, worth);
            return new Money(BigDecimal.ZERO, worth.currency());
        }
        return worth;
    }

    /** Money the customer gets back at the start of the next month. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void earn(UUID userId, UUID paymentId, Money cashback) {
        if (cashback.amount().signum() > 0) {
            jdbc.sql("""
                    INSERT INTO cashbacks (payment_id, user_id, amount, currency, month)
                    VALUES (:payment, :user, :amount, :currency, :month)
                    ON CONFLICT (payment_id) DO UPDATE SET amount = cashbacks.amount + excluded.amount""")
                    .param("payment", paymentId).param("user", userId).param("amount", cashback.amount())
                    .param("currency", cashback.currency()).param("month", month()).update();
        }
    }

    /** The payment did not happen or was given back, so its voucher is free again and its cashback is gone. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void undo(UUID paymentId) {
        jdbc.sql("DELETE FROM voucher_uses WHERE payment_id = :id").param("id", paymentId).update();
        jdbc.sql("DELETE FROM cashbacks WHERE payment_id = :id AND payout_id IS NULL").param("id", paymentId).update();
    }

    /** The voucher that is applied by itself, for offers that need no choice. */
    public Optional<String> automatic(Purchase purchase) {
        return vouchers().stream().filter(v -> !v.onceAMonth() && v.fits(purchase)).map(Voucher::code).findFirst();
    }

    /** What an automatic voucher takes off. */
    public Money discount(Purchase purchase) {
        return vouchers().stream().filter(v -> !v.onceAMonth() && v.kind() == Voucher.Kind.OFF && v.fits(purchase)).findFirst()
                .map(v -> v.worth(purchase.money())).orElse(new Money(BigDecimal.ZERO, purchase.money().currency()));
    }

    View of(UUID userId) {
        LocalDate month = month();
        BigDecimal earned = jdbc.sql("SELECT coalesce(sum(amount), 0) FROM cashbacks WHERE user_id = :user AND month = :month")
                .param("user", userId).param("month", month).query(BigDecimal.class).single();
        LocalDate next = month.plusMonths(1);
        List<Use> used = uses(userId, month);
        List<Use> before = uses(userId, month.minusMonths(1));
        boolean wasHere = jdbc.sql("SELECT created_at < :month FROM users WHERE id = :user")
                .param("month", Vietnam.startOf(month)).param("user", userId).query(Boolean.class).single();
        List<VoucherView> views = new ArrayList<>();
        for (Voucher voucher : vouchers()) {
            Optional<Use> use = use(used, voucher);
            views.add(view(voucher, use.isPresent() ? VoucherStatus.USED : VoucherStatus.USABLE, next, use.map(Use::usedAt).orElse(null)));
        }
        for (Voucher voucher : vouchers()) {
            if (wasHere && voucher.onceAMonth()) {
                Optional<Use> use = use(before, voucher);
                views.add(view(voucher, use.isPresent() ? VoucherStatus.USED : VoucherStatus.EXPIRED, month, use.map(Use::usedAt).orElse(null)));
            }
        }
        return new View(Money.vnd(earned), next, views);
    }

    /** Customers who still have to get what they earned before this month. */
    List<UUID> owed() {
        return jdbc.sql("SELECT DISTINCT user_id FROM cashbacks WHERE payout_id IS NULL AND month < :month LIMIT 500")
                .param("month", month()).query(UUID.class).list();
    }

    @Transactional
    public void payOut(UUID userId) {
        UUID wallet = wallets.accountId(userId, PaySource.WALLET);
        ledger.lock(List.of(wallet));
        Optional<Owed> owed = jdbc.sql("""
                SELECT user_id, sum(amount) AS amount, currency FROM cashbacks
                WHERE user_id = :user AND payout_id IS NULL AND month < :month GROUP BY user_id, currency""")
                .param("user", userId).param("month", month()).query(Owed.class).optional();
        if (owed.isEmpty()) {
            return;
        }
        Money money = new Money(owed.get().amount(), owed.get().currency());
        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO cashback_payouts (id, user_id, amount, currency) VALUES (:id, :user, :amount, :currency)")
                .param("id", id).param("user", userId).param("amount", money.amount()).param("currency", money.currency()).update();
        jdbc.sql("UPDATE cashbacks SET payout_id = :id WHERE user_id = :user AND payout_id IS NULL AND month < :month")
                .param("id", id).param("user", userId).param("month", month()).update();
        ledger.post(new Reference(Reference.Type.CASHBACK, id), "CASHBACK", List.of(
                Posting.debit(ledger.systemAccount(AccountKind.REWARD_EXPENSE, money.currency()), money), Posting.credit(wallet, money)));
        outbox.append(Topics.WALLETS, CASHBACK_PAID, id, new Paid(id));
    }

    public Optional<Payout> payout(UUID id) {
        return jdbc.sql("SELECT * FROM cashback_payouts WHERE id = :id").param("id", id)
                .query((rs, n) -> new Payout(id, rs.getObject("user_id", UUID.class),
                        new Money(rs.getBigDecimal("amount"), rs.getString("currency")))).optional();
    }

    private List<Voucher> vouchers() {
        return jdbc.sql("SELECT " + COLUMNS + " FROM vouchers WHERE active ORDER BY code").query(Voucher.class).list();
    }

    private List<Use> uses(UUID userId, LocalDate month) {
        return jdbc.sql("SELECT voucher_code, used_at FROM voucher_uses WHERE user_id = :user AND month = :month AND once")
                .param("user", userId).param("month", month).query(Use.class).list();
    }

    private static Optional<Use> use(List<Use> uses, Voucher voucher) {
        return uses.stream().filter(u -> u.voucherCode().equals(voucher.code())).findFirst();
    }

    private static VoucherView view(Voucher v, VoucherStatus status, LocalDate monthAfter, OffsetDateTime usedAt) {
        return new VoucherView(v.code(), v.scope(), v.kind(), v.title(), v.description(), v.source(), Money.vnd(v.minPayment()), v.amount(),
                v.percent(), v.maxAmount(), status, monthAfter.minusDays(1), usedAt);
    }

    private static LocalDate month() {
        return Vietnam.today().withDayOfMonth(1);
    }
}
