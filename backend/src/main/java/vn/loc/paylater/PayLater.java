package vn.loc.paylater;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.corebanking.BankAccounts;
import vn.loc.kyc.IdentityChecks;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;
import vn.loc.paylater.PayLaterStore.Account;
import vn.loc.paylater.PayLaterStore.Installment;
import vn.loc.paylater.PayLaterStore.Installment.State;
import vn.loc.paylater.PayLaterStore.Payment;
import vn.loc.paylater.PayLaterStore.Purchase;
import vn.loc.paylater.PayLaterStore.Status;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

/**
 * A small loan for shopping. The shop is paid at once, the customer owes Lộc the price and pays it back in up to six months.
 * Fees count as income only when they are paid.
 */
@Service
public class PayLater {

    static final Money SMALLEST_ORDER = Money.vnd(200_000);
    static final Money LATE_FEE = Money.vnd(30_000);
    static final int REPORT_AFTER_DAYS = 10;
    private static final Money ZERO = Money.vnd(0);
    private static final long STEP = 1_000_000;
    private static final long LOWEST_LIMIT = 2 * STEP;
    private static final long HIGHEST_LIMIT = 30 * STEP;
    private static final String PURPOSE = "PAY_LATER_PAYMENT";

    /** @param status NONE before the first application */
    record View(String status, boolean identified, Money limit, Money grantedLimit, Money used, Money available, int billingDay,
            boolean autopay, boolean reminds, Review review, Due due, List<PurchaseView> purchases, Money smallestOrder, Money lateFee) {
    }

    record Review(int monthsUsed, int monthsNeeded, boolean incomeOk, boolean recordOk, LocalDate againOn, boolean reminds) {
    }

    /** What has to be paid next: everything that is overdue, otherwise everything of the next day. */
    record Due(LocalDate on, long daysLate, Money money, Money lateFee, Money total, List<Line> lines) {
    }

    record Line(UUID purchaseId, String title, int number, int of, Money money) {
    }

    public record PurchaseView(UUID id, String title, String shopName, Money price, Money total, String reference, OffsetDateTime createdAt,
            List<InstallmentView> installments) {
    }

    public record InstallmentView(int number, LocalDate dueOn, Money money, Money lateFee, String status) {
    }

    record PaymentView(UUID id, String reference, Money money, Money lateFee, boolean automatic, OffsetDateTime createdAt, List<Line> lines) {
    }

    record Application(String job, Money income, Money otherPayments) {
    }

    record Changes(Money limit, Boolean autopay, Boolean reminds, Boolean remindReview) {
    }

    record Event(LocalDate day, Money money) {
    }

    private final PayLaterStore store;
    private final CreditBureau bureau;
    private final IdentityChecks identity;
    private final BankAccounts accounts;
    private final Ledger ledger;
    private final Outbox outbox;
    private final Idempotency idempotency;
    private final PayLaterProperties properties;
    private final TransactionTemplate transaction;

    PayLater(PayLaterStore store, CreditBureau bureau, IdentityChecks identity, BankAccounts accounts, Ledger ledger, Outbox outbox,
            Idempotency idempotency, PayLaterProperties properties, TransactionTemplate transaction) {
        this.store = store;
        this.bureau = bureau;
        this.identity = identity;
        this.accounts = accounts;
        this.ledger = ledger;
        this.outbox = outbox;
        this.idempotency = idempotency;
        this.properties = properties;
        this.transaction = transaction;
    }

    @Transactional(readOnly = true)
    public View of(UUID userId) {
        boolean identified = identity.cardNumberOf(userId).isPresent();
        Account a = store.find(userId).orElse(null);
        if (a == null) {
            return new View("NONE", identified, ZERO, ZERO, ZERO, ZERO, 0, false, false, null, null, List.of(), SMALLEST_ORDER, LATE_FEE);
        }
        List<Purchase> purchases = store.purchases(userId);
        List<Installment> installments = store.installments(userId);
        Money used = used(installments);
        LocalDate today = Vietnam.today();
        Due due = due(installments, titles(purchases, installments), today);
        return new View(a.status().name(), identified, a.limit(), new Money(a.grantedLimit(), a.currency()), used, available(a, used, due),
                a.billingDay(), a.autopay(), a.reminds(),
                new Review(a.monthsUsed(), a.monthsNeeded(), a.incomeOk(), a.recordOk(), a.reviewAgainOn(), a.remindReview()), due,
                purchases.stream().map(p -> view(p, installments, today)).toList(), SMALLEST_ORDER, LATE_FEE);
    }

    /** The bureau is asked outside the transaction, so a slow answer keeps no lock. */
    View apply(UUID userId, Application application) {
        String card = identity.cardNumberOf(userId).orElseThrow(() ->
                new ApiException(HttpStatus.CONFLICT, "identity_required", "Show the citizen card first"));
        requireReviewable(store.find(userId).orElse(null));
        boolean clean = bureau.isClean(card);
        transaction.executeWithoutResult(status -> {
            requireReviewable(store.findForUpdate(userId).orElse(null));
            store.save(review(userId, application, clean), application.job(), application.income(), application.otherPayments());
        });
        return of(userId);
    }

    private static void requireReviewable(Account a) {
        if (a == null || a.status() == Status.CLOSED || a.status() == Status.OFFERED) {
            return;
        }
        if (a.status() == Status.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "pay_later_active", "This customer already has a limit");
        }
        if (a.reviewAgainOn().isAfter(Vietnam.today())) {
            throw new ApiException(HttpStatus.CONFLICT, "review_too_early", "The next review is possible on " + a.reviewAgainOn());
        }
    }

    private Account review(UUID userId, Application application, boolean clean) {
        LocalDate today = Vietnam.today();
        LocalDate since = store.customerSince(userId).atZoneSameInstant(Vietnam.ZONE).toLocalDate();
        int needed = properties.minMonths();
        int used = (int) ChronoUnit.MONTHS.between(since, today);
        int withIncome = ledger.monthsWithMoneyIn(accounts.ofUser(userId).id(), Vietnam.startOf(today.minusMonths(needed)));
        long limit = limit(application);
        boolean incomeOk = withIncome >= needed && limit >= LOWEST_LIMIT;
        boolean granted = used >= needed && incomeOk && clean;
        return new Account(userId, granted ? Status.OFFERED : Status.REFUSED, used, needed, incomeOk, clean,
                BigDecimal.valueOf(granted ? limit : 0), null, Money.VND, Math.min(today.getDayOfMonth(), 28), false, true,
                granted ? null : today.plusMonths(Math.max(1, needed - used)), false);
    }

    /** A third of what is left of the income after other debt. */
    static long limit(Application application) {
        BigDecimal free = application.income().minus(application.otherPayments()).amount();
        long limit = free.divide(BigDecimal.valueOf(3 * STEP), 0, RoundingMode.DOWN).longValue() * STEP;
        return Math.max(0, Math.min(limit, HIGHEST_LIMIT));
    }

    @Transactional
    public void activate(UUID userId) {
        if (locked(userId).status() != Status.OFFERED) {
            throw new ApiException(HttpStatus.CONFLICT, "pay_later_not_offered", "There is no offer to accept");
        }
        store.setStatus(userId, Status.ACTIVE);
    }

    /** @param changes null fields stay as they are */
    @Transactional
    public void change(UUID userId, Changes changes) {
        Account a = locked(userId);
        BigDecimal limit = changes.limit() == null ? a.creditLimit() : changes.limit().amount();
        if (limit.compareTo(a.grantedLimit()) > 0 || limit.compareTo(used(store.installments(userId)).amount()) < 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "limit_invalid", "The limit lies between the debt and what was granted");
        }
        store.change(userId, limit, changes.autopay() == null ? a.autopay() : changes.autopay(),
                changes.reminds() == null ? a.reminds() : changes.reminds(),
                changes.remindReview() == null ? a.remindReview() : changes.remindReview());
    }

    @Transactional
    public void close(UUID userId) {
        Account a = locked(userId);
        if (used(store.installments(userId)).amount().signum() > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "pay_later_debt", "Pay everything back first");
        }
        if (a.status() == Status.ACTIVE || a.status() == Status.OFFERED) {
            store.setStatus(userId, Status.CLOSED);
        }
    }

    @Transactional(readOnly = true)
    public List<Plan> plans(UUID userId, Money price) {
        Account a = store.find(userId).filter(found -> found.status() == Status.ACTIVE).orElseThrow(PayLater::notActive);
        return Plan.CHOICES.stream().map(n -> Plan.of(price, n, Vietnam.today(), a.billingDay())).toList();
    }

    /** The ledger account of what the customer owes. */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID debtAccount(UUID userId) {
        return ledger.openIfMissing(Ledger.OwnerType.CUSTOMER, userId, AccountKind.CUSTOMER_LOAN, Money.VND);
    }

    /** Takes the price from the limit. The caller books it on the debt account in the same transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void buy(UUID userId, UUID paymentId, String reference, String shopName, String title, Money price, int installments) {
        Account a = store.findForUpdate(userId).filter(found -> found.status() == Status.ACTIVE).orElseThrow(PayLater::notActive);
        List<Installment> before = store.installments(userId);
        LocalDate today = Vietnam.today();
        if (before.stream().anyMatch(i -> isLate(i, today))) {
            throw new ApiException(HttpStatus.CONFLICT, "pay_later_overdue", "Pay the overdue installment first");
        }
        if (price.amount().compareTo(SMALLEST_ORDER.amount()) < 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "order_too_small",
                    "Pay later starts at " + SMALLEST_ORDER.amount().toPlainString());
        }
        if (price.amount().compareTo(a.limit().minus(used(before)).amount()) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "limit_exceeded", "The order is higher than what is left of the limit");
        }
        store.insert(new Purchase(UUID.randomUUID(), userId, paymentId, shopName, title, reference, price.amount(), BigDecimal.ZERO,
                price.currency(), null), Plan.of(price, installments, today, a.billingDay()));
    }

    /**
     * Lowers the debt when the shop gives money back, beginning with the last installment. What the customer has already paid
     * goes to the account. Returns where the money goes, or nothing when the order was paid in another way.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Posting> refund(UUID paymentId, Money money) {
        Purchase found = store.ofPayment(paymentId).orElse(null);
        if (found == null) {
            return List.of();
        }
        locked(found.userId());
        store.addRefund(found.id(), money);
        Purchase purchase = store.ofPayment(paymentId).orElseThrow();
        List<Installment> all = store.installments(found.userId()).stream().filter(i -> i.purchaseId().equals(found.id()))
                .sorted(Comparator.comparing(Installment::number).reversed()).toList();
        Money fee = Plan.fee(purchase.net(), all.size());
        BigDecimal left = money.amount();
        for (Installment i : all) {
            if (i.status() == State.DUE) {
                BigDecimal part = left.min(i.principal());
                left = left.subtract(part);
                store.lower(i, i.principal().subtract(part), fee);
            }
        }
        List<Posting> postings = new ArrayList<>();
        Money toDebt = money.minus(new Money(left, money.currency()));
        if (toDebt.amount().signum() > 0) {
            postings.add(Posting.credit(debtAccount(found.userId()), toDebt));
        }
        if (left.signum() > 0) {
            postings.add(Posting.credit(accounts.ofUser(found.userId()).id(), new Money(left, money.currency())));
        }
        return postings;
    }

    @Transactional(readOnly = true)
    public Optional<PurchaseView> ofPayment(UUID userId, UUID paymentId) {
        return store.ofPayment(paymentId).filter(p -> p.userId().equals(userId))
                .map(p -> view(p, store.installments(userId), Vietnam.today()));
    }

    /** @param total what the customer saw, so nobody pays an amount that changed meanwhile */
    @Transactional
    public PaymentView pay(UUID userId, String key, Money total) {
        return idempotency.run(userId, "POST /pay-later/payments", key, total, PaymentView.class, () -> {
            locked(userId);
            Due due = due(userId).orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "nothing_due", "There is nothing to pay"));
            if (!due.total().equals(total)) {
                throw new ApiException(HttpStatus.CONFLICT, "due_changed", "The amount is now " + due.total().amount().toPlainString());
            }
            return payment(userId, pay(userId, due, false).orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                    "insufficient_funds", "There is not enough available money"))).orElseThrow();
        });
    }

    private Optional<UUID> pay(UUID userId, Due due, boolean automatic) {
        LocalDate today = Vietnam.today();
        List<Installment> paid = dueInstallments(store.installments(userId), today);
        UUID id = UUID.randomUUID();
        BigDecimal principal = paid.stream().map(Installment::principal).reduce(BigDecimal.ZERO, BigDecimal::add);
        Money debt = new Money(principal, due.total().currency());
        Money fees = due.total().minus(debt);
        List<Posting> postings = new ArrayList<>(List.of(Posting.debit(accounts.ofUser(userId).id(), due.total()),
                Posting.credit(debtAccount(userId), debt)));
        if (fees.amount().signum() > 0) {
            postings.add(Posting.credit(ledger.systemAccount(AccountKind.FEE_REVENUE, fees.currency()), fees));
        }
        if (!ledger.tryPost(new Reference(Reference.Type.PAY_LATER_PAYMENT, id), PURPOSE, postings)) {
            return Optional.empty();
        }
        store.insert(new Payment(id, userId, due.total().amount(), due.total().currency(), Crypto.newReference("TS"), automatic, null));
        paid.forEach(i -> store.markPaid(i, lateFee(i, today), id));
        return Optional.of(id);
    }

    @Transactional(readOnly = true)
    public Optional<PaymentView> payment(UUID userId, UUID id) {
        return store.payment(id).filter(p -> p.userId().equals(userId)).map(p -> {
            List<Installment> all = store.installments(userId);
            List<Installment> paid = all.stream().filter(i -> id.equals(i.paymentId())).toList();
            Map<UUID, Titled> titles = titles(store.purchases(userId), all);
            Money late = new Money(paid.stream().map(Installment::lateFee).reduce(BigDecimal.ZERO, BigDecimal::add), p.currency());
            return new PaymentView(p.id(), p.reference(), p.money(), late, p.automatic(), p.createdAt(),
                    paid.stream().map(i -> line(i, titles)).toList());
        });
    }

    List<UUID> toHandle(LocalDate today) {
        return store.owingUntil(today.plusDays(3));
    }

    List<UUID> toReviewAgain(LocalDate today) {
        return store.toReviewAgain(today);
    }

    @Transactional
    public void remindOfReview(UUID userId, LocalDate today) {
        Account a = locked(userId);
        tell(userId, "review-again", a.reviewAgainOn(), ZERO);
    }

    /** Reminds, pays by itself and warns. Runs as often as it likes: each piece of news goes out once. */
    @Transactional
    public void handle(UUID userId, LocalDate today) {
        Account a = locked(userId);
        Due due = due(userId).orElse(null);
        if (due == null) {
            return;
        }
        if (due.on().isAfter(today)) {
            if (a.reminds() && !due.on().isAfter(today.plusDays(3))) {
                tell(userId, "due-soon", due.on(), due.total());
            }
            return;
        }
        if (a.autopay()) {
            Optional<UUID> payment = pay(userId, due, true);
            if (payment.isPresent()) {
                tell(userId, "autopaid", due.on(), due.total());
                return;
            }
            tell(userId, "autopay-failed", today, due.total());
        } else if (due.on().equals(today) && a.reminds()) {
            tell(userId, "due-today", due.on(), due.total());
        }
        if (due.daysLate() > 0) {
            tell(userId, "overdue", due.on(), due.total());
        }
        if (due.daysLate() >= REPORT_AFTER_DAYS && tell(userId, "reported", due.on(), due.total())) {
            // A failure rolls the notice back, so the next run tries again.
            identity.cardNumberOf(userId).ifPresent(bureau::reportOverdue);
        }
    }

    private boolean tell(UUID userId, String kind, LocalDate day, Money money) {
        boolean first = store.notice(userId, kind, day);
        if (first) {
            outbox.append(Topics.PAY_LATER, "pay-later." + kind, userId, new Event(day, money));
        }
        return first;
    }

    private Optional<Due> due(UUID userId) {
        List<Installment> installments = store.installments(userId);
        return Optional.ofNullable(due(installments, titles(store.purchases(userId), installments), Vietnam.today()));
    }

    private static Due due(List<Installment> installments, Map<UUID, Titled> titles, LocalDate today) {
        List<Installment> parts = dueInstallments(installments, today);
        if (parts.isEmpty()) {
            return null;
        }
        LocalDate on = parts.getFirst().dueOn();
        Money money = sum(parts, PayLater::money);
        Money late = sum(parts, i -> lateFee(i, today));
        return new Due(on, Math.max(0, ChronoUnit.DAYS.between(on, today)), money, late, money.plus(late),
                parts.stream().map(i -> line(i, titles)).toList());
    }

    private static List<Installment> dueInstallments(List<Installment> installments, LocalDate today) {
        List<Installment> open = installments.stream().filter(i -> i.status() == State.DUE).toList();
        if (open.isEmpty()) {
            return open;
        }
        LocalDate first = open.getFirst().dueOn();
        return open.stream().filter(i -> first.isBefore(today) ? isLate(i, today) : i.dueOn().equals(first)).toList();
    }

    private static boolean isLate(Installment i, LocalDate today) {
        return i.status() == State.DUE && i.dueOn().isBefore(today);
    }

    private static Money money(Installment i) {
        return Money.vnd(i.principal().add(i.fee()));
    }

    private static Money lateFee(Installment i, LocalDate today) {
        return isLate(i, today) ? LATE_FEE : Money.vnd(i.lateFee());
    }

    private static Money sum(List<Installment> installments, Function<Installment, Money> what) {
        return installments.stream().map(what).reduce(ZERO, Money::plus);
    }

    private static Money used(List<Installment> installments) {
        return Money.vnd(installments.stream().filter(i -> i.status() == State.DUE).map(Installment::principal)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Nothing can be bought while something is overdue. */
    private static Money available(Account a, Money used, Due due) {
        return a.status() != Status.ACTIVE || due != null && due.daysLate() > 0 ? ZERO : a.limit().minus(used);
    }

    private record Titled(String title, int installments) {
    }

    private static Map<UUID, Titled> titles(List<Purchase> purchases, List<Installment> installments) {
        Map<UUID, Long> counts = installments.stream().collect(Collectors.groupingBy(Installment::purchaseId, Collectors.counting()));
        return purchases.stream().collect(Collectors.toMap(Purchase::id, p -> new Titled(p.title(), counts.get(p.id()).intValue())));
    }

    private static Line line(Installment i, Map<UUID, Titled> titles) {
        Titled purchase = titles.get(i.purchaseId());
        return new Line(i.purchaseId(), purchase.title(), i.number(), purchase.installments(), money(i));
    }

    private static PurchaseView view(Purchase p, List<Installment> installments, LocalDate today) {
        List<Installment> own = installments.stream().filter(i -> i.purchaseId().equals(p.id())).toList();
        return new PurchaseView(p.id(), p.title(), p.shopName(), new Money(p.amount(), p.currency()), sum(own, PayLater::money), p.reference(),
                p.createdAt(), own.stream().map(i -> new InstallmentView(i.number(), i.dueOn(), money(i), lateFee(i, today),
                        isLate(i, today) ? "LATE" : i.status().name())).toList());
    }

    private Account locked(UUID userId) {
        return store.findForUpdate(userId).orElseThrow(PayLater::notActive);
    }

    private static ApiException notActive() {
        return new ApiException(HttpStatus.CONFLICT, "pay_later_inactive", "Pay later is not turned on");
    }
}
