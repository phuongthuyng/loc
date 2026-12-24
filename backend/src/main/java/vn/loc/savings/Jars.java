package vn.loc.savings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.corebanking.BankAccounts;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

/** Moves money between the main account and the jars. The jar row is always locked before the ledger. */
@Service
class Jars {

    static final int MAX_OPEN = 20;
    /** A monthly payment without enough money is tried on three days, then skipped until the next month. */
    private static final int MAX_TRIES = 3;
    private static final BigDecimal ROUND_TO = new BigDecimal("10000");

    private final JarStore jars;
    private final BankAccounts accounts;
    private final Ledger ledger;
    private final Idempotency idempotency;

    Jars(JarStore jars, BankAccounts accounts, Ledger ledger, Idempotency idempotency) {
        this.jars = jars;
        this.accounts = accounts;
        this.ledger = ledger;
        this.idempotency = idempotency;
    }

    @Transactional
    public JarView create(UUID userId, String key, Jar.Plan plan) {
        return idempotency.run(userId, "POST /jars", key, plan, JarView.class, () -> {
            jars.lockOwner(userId);
            if (jars.openOfUser(userId).size() >= MAX_OPEN) {
                throw new ApiException(HttpStatus.CONFLICT, "too_many_jars", "A customer can have " + MAX_OPEN + " jars");
            }
            if (plan.roundUp()) {
                jars.stopRoundUps(userId);
            }
            UUID id = UUID.randomUUID();
            jars.insert(id, userId, plan, firstDeposit(plan));
            return view(id);
        });
    }

    List<JarView> ofUser(UUID userId) {
        return jars.openOfUser(userId).stream().map(JarView::of).toList();
    }

    @Transactional
    public JarView change(UUID userId, UUID id, Jar.Plan plan) {
        jars.lockOwner(userId);
        Jar jar = lock(userId, id);
        if (plan.roundUp() && !jar.roundUp()) {
            jars.stopRoundUps(userId);
        }
        boolean samePayments = Objects.equals(jar.monthlyDay(), plan.monthlyDay()) && jar.nextDepositOn() != null;
        jars.change(id, plan, samePayments ? jar.nextDepositOn() : firstDeposit(plan));
        return view(id);
    }

    @Transactional
    public JarView deposit(UUID userId, UUID id, String key, Money money) {
        return idempotency.run(userId, "POST /jars/deposits", key, List.of(id, money), JarView.class, () -> {
            if (!tryPutIn(lock(userId, id), UUID.randomUUID(), Jar.MoveKind.DEPOSIT, money)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds", "There is not enough available money");
            }
            return view(id);
        });
    }

    @Transactional
    public JarView withdraw(UUID userId, UUID id, String key, Money money) {
        return idempotency.run(userId, "POST /jars/withdrawals", key, List.of(id, money), JarView.class, () -> {
            Jar jar = lock(userId, id);
            if (jar.balance().compareTo(money.amount()) < 0) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds", "There is not that much in the jar");
            }
            takeOut(jar, money);
            return view(id);
        });
    }

    /** Everything in the jar goes back to the account. */
    @Transactional
    public JarView close(UUID userId, UUID id) {
        Jar jar = lock(userId, id);
        if (jar.balance().signum() > 0) {
            takeOut(jar, new Money(jar.balance(), jar.currency()));
        }
        jars.close(id);
        return view(id);
    }

    List<Jar.Move> moves(UUID userId, UUID id, int limit) {
        return jars.moves(own(userId, jars.find(id)).id(), limit);
    }

    @Transactional
    public void payMonthly(UUID id, LocalDate today) {
        Jar jar = jars.findForUpdate(id).orElseThrow();
        if (jar.status() != Jar.Status.OPEN || jar.nextDepositOn() == null || jar.nextDepositOn().isAfter(today)) {
            return;
        }
        LocalDate planned = jar.nextDepositOn().minusDays(jar.missedTries());
        boolean paid = jar.isFull() || tryPutIn(jar, UUID.randomUUID(), Jar.MoveKind.MONTHLY, jar.nextMonthlyDeposit());
        if (!paid && jar.missedTries() + 1 < MAX_TRIES) {
            jars.schedule(id, jar.nextDepositOn().plusDays(1), jar.missedTries() + 1);
        } else {
            jars.schedule(id, Jar.dayIn(YearMonth.from(planned).plusMonths(1), jar.monthlyDay()), 0);
        }
    }

    /**
     * Puts the loose change of one spending into the jar the customer chose for it.
     *
     * @param eventId also names the move, so an event that arrives twice moves money once
     */
    @Transactional
    public void roundUp(UUID eventId, UUID userId, Money spent) {
        Optional<Jar> jar = jars.roundUpJarForUpdate(userId);
        BigDecimal over = spent.amount().remainder(ROUND_TO);
        if (jar.isEmpty() || over.signum() == 0 || jars.hasMove(eventId)) {
            return;
        }
        // Without enough money there is simply nothing to round up.
        tryPutIn(jar.get(), eventId, Jar.MoveKind.ROUND_UP, new Money(ROUND_TO.subtract(over), spent.currency()));
    }

    private boolean tryPutIn(Jar jar, UUID moveId, Jar.MoveKind kind, Money money) {
        UUID inJars = jarsAccount(jar.userId(), jar.currency());
        boolean moved = ledger.tryPost(new Reference(Reference.Type.JAR_MOVE, moveId), kind.name(), List.of(
                Posting.debit(accounts.ofUser(jar.userId()).id(), money), Posting.credit(inJars, money)));
        if (moved) {
            jars.addMove(moveId, jar.id(), kind, money);
        }
        return moved;
    }

    private void takeOut(Jar jar, Money money) {
        UUID moveId = UUID.randomUUID();
        ledger.post(new Reference(Reference.Type.JAR_MOVE, moveId), Jar.MoveKind.WITHDRAWAL.name(), List.of(
                Posting.debit(jarsAccount(jar.userId(), jar.currency()), money),
                Posting.credit(accounts.ofUser(jar.userId()).id(), money)));
        jars.addMove(moveId, jar.id(), Jar.MoveKind.WITHDRAWAL, money);
    }

    private UUID jarsAccount(UUID userId, String currency) {
        return ledger.openIfMissing(Ledger.OwnerType.CUSTOMER, userId, AccountKind.CUSTOMER_JARS, currency);
    }

    private static LocalDate firstDeposit(Jar.Plan plan) {
        return plan.monthlyDay() == null ? null : Jar.firstDeposit(Vietnam.today(), plan.monthlyDay());
    }

    private Jar lock(UUID userId, UUID id) {
        Jar jar = own(userId, jars.findForUpdate(id));
        if (jar.status() != Jar.Status.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "jar_closed", "This jar is closed");
        }
        return jar;
    }

    private static Jar own(UUID userId, Optional<Jar> jar) {
        return jar.filter(j -> j.userId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "jar_not_found", "No jar has this id"));
    }

    private JarView view(UUID id) {
        return JarView.of(jars.find(id).orElseThrow());
    }
}
