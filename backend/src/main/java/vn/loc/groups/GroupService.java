package vn.loc.groups;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.groups.GroupStore.Expense;
import vn.loc.groups.GroupStore.Group;
import vn.loc.groups.GroupStore.Member;
import vn.loc.groups.GroupStore.Method;
import vn.loc.groups.GroupStore.Payment;
import vn.loc.groups.GroupStore.PaymentStatus;
import vn.loc.groups.GroupStore.Reminder;
import vn.loc.groups.GroupStore.Share;
import vn.loc.ledger.Reference;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;
import vn.loc.wallet.WalletMoves;

/** Friends who share costs. Expenses are only notes: money moves when somebody pays a debt through Lộc. */
@Service
public class GroupService {

    static final int MOST_MEMBERS = 30;

    /** A person to add: a customer by phone number, or anybody by name. */
    record Person(String phone, String name) {
    }

    record MemberView(UUID id, String name, boolean me, boolean usesLoc, boolean left, Money net) {
    }

    record ShareView(UUID memberId, Money money) {
    }

    record ExpenseView(UUID id, String title, Money money, UUID paidBy, boolean mine, OffsetDateTime createdAt, List<ShareView> shares) {
    }

    /** A payment that is still to be made, or the cash for it that waits to be confirmed. */
    record DebtView(UUID from, UUID to, Money money, UUID waitingPaymentId, OffsetDateTime remindedAt) {
    }

    record PaymentView(UUID id, UUID from, UUID to, Money money, Method method, PaymentStatus status, OffsetDateTime createdAt) {
    }

    record View(UUID id, String name, String inviteCode, OffsetDateTime settledAt, Money total, Money paid, Money share, Money net,
            List<MemberView> members, List<DebtView> debts, List<PaymentView> payments, List<ExpenseView> expenses) {
    }

    /** @param withName the only person the customer has something open with, null when there are more */
    record Line(UUID id, String name, int members, Money net, String withName) {
    }

    record Overview(Money net, List<Line> groups) {
    }

    record PublicMember(UUID id, String name, boolean usesLoc) {
    }

    record Invite(String name, Money total, List<PublicMember> members, List<ExpenseView> expenses, List<DebtView> debts) {
    }

    record Receipt(UUID id, UUID groupId, String groupName, String toName, Money money, PaySource source, String reference,
            Money left, OffsetDateTime createdAt) {
    }

    /** For the news and the list of spending. */
    public record Paid(UUID groupId, String groupName, UUID fromUserId, String fromName, UUID toUserId, String toName, Money money,
            boolean cash, OffsetDateTime at) {
    }

    public record Told(UUID groupId, String groupName, String byName, String title, Money money, Map<UUID, Money> shares) {
    }

    public record Reminded(UUID groupId, String groupName, UUID userId, String toName, Money money) {
    }

    private record PaymentEvent(UUID id) {
    }

    private record ReminderEvent(UUID groupId, UUID memberId, UUID toMemberId, BigDecimal amount) {
    }

    private final GroupStore store;
    private final BankAccounts accounts;
    private final WalletMoves money;
    private final Outbox outbox;
    private final Idempotency idempotency;

    GroupService(GroupStore store, BankAccounts accounts, WalletMoves money, Outbox outbox, Idempotency idempotency) {
        this.store = store;
        this.accounts = accounts;
        this.money = money;
        this.outbox = outbox;
        this.idempotency = idempotency;
    }

    @Transactional(readOnly = true)
    Overview overview(UUID userId) {
        List<Line> lines = store.of(userId).stream().map(g -> line(userId, g)).toList();
        return new Overview(lines.stream().map(Line::net).reduce(Money.vnd(0), Money::plus), lines);
    }

    private Line line(UUID userId, Group group) {
        List<Member> members = store.members(group.id());
        Member me = me(members, userId);
        Map<UUID, BigDecimal> nets = store.nets(group.id());
        List<UUID> others = Debts.of(nets).stream().filter(d -> d.from().equals(me.id()) || d.to().equals(me.id()))
                .map(d -> d.from().equals(me.id()) ? d.to() : d.from()).toList();
        return new Line(group.id(), group.name(), (int) members.stream().filter(m -> m.leftAt() == null).count(),
                Money.vnd(nets.getOrDefault(me.id(), BigDecimal.ZERO)),
                others.size() == 1 ? byId(members).get(others.getFirst()).name() : null);
    }

    @Transactional
    View create(UUID userId, String key, String name, List<Person> people) {
        record Request(String name, List<Person> people) {
        }
        return idempotency.run(userId, "POST /groups", key, new Request(name, people), View.class, () -> {
            UUID id = store.create(name);
            store.addMember(id, userId, accounts.ofUser(userId).ownerName());
            people.forEach(person -> add(id, person));
            return view(userId, id);
        });
    }

    @Transactional
    View addMember(UUID userId, UUID groupId, Person person) {
        require(userId, groupId);
        add(groupId, person);
        return view(userId, groupId);
    }

    private void add(UUID groupId, Person person) {
        List<Member> members = store.members(groupId).stream().filter(m -> m.leftAt() == null).toList();
        if (members.size() >= MOST_MEMBERS) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "group_full", "A group has at most " + MOST_MEMBERS + " members");
        }
        if (person.phone() == null) {
            store.addMember(groupId, null, person.name());
            return;
        }
        BankAccount found = accounts.byNumber(person.phone()).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "recipient_not_found", "This phone number does not use Lộc"));
        if (members.stream().anyMatch(m -> found.userId().equals(m.userId()))) {
            throw alreadyIn();
        }
        store.addMember(groupId, found.userId(), found.ownerName());
    }

    @Transactional
    void removeMember(UUID userId, UUID groupId, UUID memberId) {
        List<Member> members = require(userId, groupId);
        Member leaving = member(members, memberId);
        if (store.nets(groupId).getOrDefault(leaving.id(), BigDecimal.ZERO).signum() != 0 || isWaiting(groupId, leaving.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "member_not_even", "Settle what this person owes or gets back first");
        }
        store.removeMember(leaving.id());
    }

    private boolean isWaiting(UUID groupId, UUID memberId) {
        return store.payments(groupId).stream().anyMatch(p -> p.status() == PaymentStatus.WAITING
                && (p.fromMember().equals(memberId) || p.toMember().equals(memberId)));
    }

    @Transactional
    View rename(UUID userId, UUID groupId, String name) {
        require(userId, groupId);
        store.rename(groupId, name);
        return view(userId, groupId);
    }

    /** @param shares null to split equally between {@code among} */
    @Transactional
    View addExpense(UUID userId, String key, UUID groupId, String title, Money amount, UUID paidBy, List<UUID> among,
            Map<UUID, BigDecimal> shares) {
        record Request(UUID groupId, String title, Money amount, UUID paidBy, List<UUID> among, Map<UUID, BigDecimal> shares) {
        }
        Request request = new Request(groupId, title, amount, paidBy, among, shares);
        return idempotency.run(userId, "POST /groups/expenses", key, request, View.class, () -> {
            List<Member> members = require(userId, groupId);
            Member payer = member(members, paidBy);
            Map<UUID, BigDecimal> parts = shares != null ? shares : Debts.equally(amount.amount(), List.copyOf(new LinkedHashSet<>(among)));
            parts.keySet().forEach(id -> member(members, id));
            BigDecimal sum = parts.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.compareTo(amount.amount()) != 0 || parts.values().stream().anyMatch(part -> part.signum() <= 0)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "shares_differ", "The shares do not add up to the amount");
            }
            UUID id = store.addExpense(groupId, title, amount, payer.id(), me(members, userId).id(), parts);
            outbox.append(Topics.GROUPS, "group.expense-added", id, new PaymentEvent(id));
            return view(userId, groupId);
        });
    }

    @Transactional
    View removeExpense(UUID userId, UUID groupId, UUID expenseId) {
        List<Member> members = require(userId, groupId);
        Expense expense = store.expense(expenseId).filter(e -> e.groupId().equals(groupId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "expense_not_found", "This group has no such expense"));
        UUID me = me(members, userId).id();
        if (!expense.createdBy().equals(me) && !expense.paidBy().equals(me)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "expense_not_yours", "Only who added or paid an expense may remove it");
        }
        store.removeExpense(expenseId);
        closeWhenEven(groupId);
        return view(userId, groupId);
    }

    /** Reminds everybody who owes the customer. @return the names of the people who got a message */
    @Transactional
    List<String> remind(UUID userId, UUID groupId) {
        List<Member> members = require(userId, groupId);
        Member me = me(members, userId);
        Map<UUID, Member> byId = byId(members);
        return Debts.of(store.nets(groupId)).stream()
                .filter(d -> d.to().equals(me.id()) && byId.get(d.from()).userId() != null && store.remind(groupId, d.from(), me.id()))
                .map(d -> {
                    outbox.append(Topics.GROUPS, "group.reminded", groupId, new ReminderEvent(groupId, d.from(), me.id(), d.amount()));
                    return byId.get(d.from()).name();
                }).toList();
    }

    /** @param expected what the customer saw. Somebody may have changed the group since. */
    @Transactional
    Receipt pay(UUID userId, String key, UUID groupId, UUID toMember, Money expected, PaySource source) {
        record Request(UUID groupId, UUID toMember, Money expected, PaySource source) {
        }
        return idempotency.run(userId, "POST /groups/payments", key, new Request(groupId, toMember, expected, source), Receipt.class, () -> {
            List<Member> members = require(userId, groupId);
            Member me = me(members, userId);
            Member to = member(members, toMember);
            requireDebt(groupId, me.id(), to.id(), expected);
            if (to.userId() == null) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "recipient_not_found", "This person does not use Lộc");
            }
            Payment payment = store.addPayment(groupId, me.id(), to.id(), expected, Method.LOC, source, PaymentStatus.DONE);
            money.pay(new Reference(Reference.Type.GROUP_PAYMENT, payment.id()), userId, to.userId(), source, expected);
            outbox.append(Topics.GROUPS, "group.paid", payment.id(), new PaymentEvent(payment.id()));
            closeWhenEven(groupId);
            return receipt(payment);
        });
    }

    /** The customer says that a debt was paid in cash. It counts after the other person agrees. */
    @Transactional
    View payInCash(UUID userId, UUID groupId, UUID toMember, Money expected) {
        List<Member> members = require(userId, groupId);
        Member me = me(members, userId);
        Member to = member(members, toMember);
        requireDebt(groupId, me.id(), to.id(), expected);
        // Nobody could confirm for a person without an account.
        boolean confirms = to.userId() != null;
        Payment payment = store.addPayment(groupId, me.id(), to.id(), expected, Method.CASH, null,
                confirms ? PaymentStatus.WAITING : PaymentStatus.DONE);
        if (confirms) {
            outbox.append(Topics.GROUPS, "group.cash-reported", payment.id(), new PaymentEvent(payment.id()));
        }
        closeWhenEven(groupId);
        return view(userId, groupId);
    }

    @Transactional
    View answerCash(UUID userId, UUID groupId, UUID paymentId, boolean received) {
        List<Member> members = require(userId, groupId);
        UUID me = me(members, userId).id();
        store.payment(paymentId).filter(p -> p.groupId().equals(groupId) && p.toMember().equals(me) && p.status() == PaymentStatus.WAITING)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "cash_not_waiting", "No cash waits for this answer"));
        store.setStatus(paymentId, received ? PaymentStatus.DONE : PaymentStatus.REFUSED);
        outbox.append(Topics.GROUPS, received ? "group.cash-confirmed" : "group.cash-refused", paymentId, new PaymentEvent(paymentId));
        closeWhenEven(groupId);
        return view(userId, groupId);
    }

    /** The customer has everything the others owed, in whatever way they paid. */
    @Transactional
    View receivedAll(UUID userId, UUID groupId) {
        UUID me = me(require(userId, groupId), userId).id();
        store.payments(groupId).stream().filter(p -> p.status() == PaymentStatus.WAITING && p.toMember().equals(me)).forEach(p -> {
            store.setStatus(p.id(), PaymentStatus.DONE);
            outbox.append(Topics.GROUPS, "group.cash-confirmed", p.id(), new PaymentEvent(p.id()));
        });
        Debts.of(store.nets(groupId)).stream().filter(d -> d.to().equals(me)).forEach(d -> {
            Payment payment = store.addPayment(groupId, d.from(), me, Money.vnd(d.amount()), Method.CASH, null, PaymentStatus.DONE);
            outbox.append(Topics.GROUPS, "group.cash-confirmed", payment.id(), new PaymentEvent(payment.id()));
        });
        closeWhenEven(groupId);
        return view(userId, groupId);
    }

    private void closeWhenEven(UUID groupId) {
        store.setSettled(groupId, store.nets(groupId).values().stream().allMatch(net -> net.signum() == 0));
    }

    private void requireDebt(UUID groupId, UUID from, UUID to, Money expected) {
        if (store.payments(groupId).stream().anyMatch(p -> p.status() == PaymentStatus.WAITING && p.fromMember().equals(from) && p.toMember().equals(to))) {
            throw new ApiException(HttpStatus.CONFLICT, "cash_waiting", "The cash for this debt still waits to be confirmed");
        }
        if (Debts.of(store.nets(groupId)).stream().noneMatch(d -> d.from().equals(from) && d.to().equals(to)
                && d.amount().compareTo(expected.amount()) == 0)) {
            throw new ApiException(HttpStatus.CONFLICT, "debt_changed", "This debt has changed");
        }
    }

    @Transactional(readOnly = true)
    Receipt receipt(UUID userId, UUID paymentId) {
        Payment payment = store.payment(paymentId).filter(p -> p.method() == Method.LOC).orElseThrow(GroupService::paymentNotFound);
        Member from = byId(store.members(payment.groupId())).get(payment.fromMember());
        if (!userId.equals(from.userId())) {
            throw paymentNotFound();
        }
        return receipt(payment);
    }

    private Receipt receipt(Payment p) {
        BigDecimal left = Debts.of(store.nets(p.groupId())).stream().filter(d -> d.from().equals(p.fromMember()) && d.to().equals(p.toMember()))
                .map(Debts.Debt::amount).findFirst().orElse(BigDecimal.ZERO);
        return new Receipt(p.id(), p.groupId(), store.get(p.groupId()).name(), byId(store.members(p.groupId())).get(p.toMember()).name(),
                p.money(), p.source(), p.reference(), Money.vnd(left), p.createdAt());
    }

    @Transactional(readOnly = true)
    Invite invite(String code) {
        Group group = byInvite(code);
        List<Member> members = store.members(group.id());
        return new Invite(group.name(), total(store.expenses(group.id())), members.stream().filter(m -> m.leftAt() == null)
                .map(m -> new PublicMember(m.id(), m.name(), m.userId() != null)).toList(),
                expenses(group.id(), null), debts(group.id()));
    }

    /** @param memberId the entry that friends made for this person before, or null for somebody new */
    @Transactional
    View join(UUID userId, String code, UUID memberId) {
        Group group = byInvite(code);
        store.lock(group.id());
        List<Member> members = store.members(group.id());
        if (members.stream().anyMatch(m -> userId.equals(m.userId()) && m.leftAt() == null)) {
            return view(userId, group.id());
        }
        String name = accounts.ofUser(userId).ownerName();
        if (memberId == null) {
            if (members.stream().filter(m -> m.leftAt() == null).count() >= MOST_MEMBERS) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "group_full", "A group has at most " + MOST_MEMBERS + " members");
            }
            store.addMember(group.id(), userId, name);
        } else {
            Member entry = member(members, memberId);
            if (entry.userId() != null) {
                throw alreadyIn();
            }
            store.claimMember(entry.id(), userId, name);
        }
        return view(userId, group.id());
    }

    @Transactional(readOnly = true)
    View get(UUID userId, UUID groupId) {
        requireMember(userId, groupId);
        return view(userId, groupId);
    }

    private View view(UUID userId, UUID groupId) {
        Group group = store.get(groupId);
        List<Member> members = store.members(groupId);
        UUID me = me(members, userId).id();
        Map<UUID, BigDecimal> nets = store.nets(groupId);
        List<Expense> expenses = store.expenses(groupId);
        BigDecimal paid = expenses.stream().filter(e -> e.paidBy().equals(me)).map(Expense::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal share = store.shares(groupId).stream().filter(s -> s.memberId().equals(me)).map(Share::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<PaymentView> payments = store.payments(groupId).stream()
                .map(p -> new PaymentView(p.id(), p.fromMember(), p.toMember(), p.money(), p.method(), p.status(), p.createdAt())).toList();
        return new View(groupId, group.name(), group.inviteCode(), group.settledAt(), total(expenses), Money.vnd(paid), Money.vnd(share),
                Money.vnd(nets.getOrDefault(me, BigDecimal.ZERO)), members.stream().map(m -> new MemberView(m.id(), m.name(), m.id().equals(me),
                        m.userId() != null, m.leftAt() != null, Money.vnd(nets.getOrDefault(m.id(), BigDecimal.ZERO)))).toList(),
                debts(groupId), payments, expenses(groupId, me));
    }

    private List<DebtView> debts(UUID groupId) {
        List<Payment> waiting = store.payments(groupId).stream().filter(p -> p.status() == PaymentStatus.WAITING).toList();
        List<Reminder> reminders = store.reminders(groupId);
        return Debts.of(store.nets(groupId)).stream().map(d -> new DebtView(d.from(), d.to(), Money.vnd(d.amount()),
                waiting.stream().filter(p -> p.fromMember().equals(d.from()) && p.toMember().equals(d.to())).map(Payment::id).findFirst().orElse(null),
                reminders.stream().filter(r -> r.fromMember().equals(d.from()) && r.toMember().equals(d.to())).map(Reminder::remindedAt)
                        .findFirst().orElse(null))).toList();
    }

    /** @param me null when nobody is signed in */
    private List<ExpenseView> expenses(UUID groupId, UUID me) {
        Map<UUID, List<Share>> shares = store.shares(groupId).stream().collect(Collectors.groupingBy(Share::expenseId));
        return store.expenses(groupId).stream().map(e -> new ExpenseView(e.id(), e.title(), new Money(e.amount(), e.currency()), e.paidBy(),
                e.createdBy().equals(me) || e.paidBy().equals(me), e.createdAt(),
                shares.getOrDefault(e.id(), List.of()).stream().sorted(Comparator.comparing(Share::memberId))
                        .map(s -> new ShareView(s.memberId(), Money.vnd(s.amount()))).toList())).toList();
    }

    public Optional<Paid> paid(UUID paymentId) {
        return store.payment(paymentId).map(p -> {
            Map<UUID, Member> members = byId(store.members(p.groupId()));
            Member from = members.get(p.fromMember());
            Member to = members.get(p.toMember());
            return new Paid(p.groupId(), store.get(p.groupId()).name(), from.userId(), from.name(), to.userId(), to.name(), p.money(),
                    p.method() == Method.CASH, p.createdAt());
        });
    }

    /** Whom to tell about a new expense: everybody with a share, except who added it. */
    public Optional<Told> told(UUID expenseId) {
        return store.expense(expenseId).map(e -> {
            Map<UUID, Member> members = byId(store.members(e.groupId()));
            Map<UUID, Money> shares = new HashMap<>();
            store.shares(e.groupId()).stream().filter(s -> s.expenseId().equals(expenseId) && !s.memberId().equals(e.createdBy())
                    && members.get(s.memberId()).userId() != null)
                    .forEach(s -> shares.put(members.get(s.memberId()).userId(), Money.vnd(s.amount())));
            return new Told(e.groupId(), store.get(e.groupId()).name(), members.get(e.createdBy()).name(), e.title(),
                    new Money(e.amount(), e.currency()), shares);
        });
    }

    public Reminded reminded(UUID groupId, UUID memberId, UUID toMemberId, BigDecimal amount) {
        Map<UUID, Member> members = byId(store.members(groupId));
        return new Reminded(groupId, store.get(groupId).name(), members.get(memberId).userId(), members.get(toMemberId).name(), Money.vnd(amount));
    }

    private Group byInvite(String code) {
        return store.byInvite(code).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "group_not_found", "No group has this link"));
    }

    /** Checks that the customer is in the group and locks it for a change. */
    private List<Member> require(UUID userId, UUID groupId) {
        requireMember(userId, groupId);
        store.lock(groupId);
        return store.members(groupId);
    }

    private void requireMember(UUID userId, UUID groupId) {
        if (store.members(groupId).stream().noneMatch(m -> userId.equals(m.userId()) && m.leftAt() == null)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "group_not_found", "You are in no group with this id");
        }
    }

    private static Member me(List<Member> members, UUID userId) {
        return members.stream().filter(m -> userId.equals(m.userId()) && m.leftAt() == null).findFirst().orElseThrow();
    }

    private static Member member(List<Member> members, UUID id) {
        return members.stream().filter(m -> m.id().equals(id) && m.leftAt() == null).findFirst().orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "member_not_found", "This group has no such member"));
    }

    private static Map<UUID, Member> byId(List<Member> members) {
        return members.stream().collect(Collectors.toMap(Member::id, Function.identity()));
    }

    private static Money total(List<Expense> expenses) {
        return Money.vnd(expenses.stream().map(Expense::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static ApiException alreadyIn() {
        return new ApiException(HttpStatus.CONFLICT, "member_exists", "This person is already in the group");
    }

    private static ApiException paymentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "group_payment_not_found", "No payment has this id");
    }
}
