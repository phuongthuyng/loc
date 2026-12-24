package vn.loc.savings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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

/** Money put away for a fixed term. The interest is booked when the term ends, together with the money it belongs to. */
@Service
class Deposits {

    private static final String OPENING = "SAVINGS_OPENING";
    private static final String PAYOUT = "SAVINGS_PAYOUT";
    private static final String INTEREST = "SAVINGS_INTEREST";

    record Quote(Money principal, int termMonths, BigDecimal rate, LocalDate maturesOn, Money interest, Money total) {
    }

    private final DepositStore deposits;
    private final BankAccounts accounts;
    private final Ledger ledger;
    private final Idempotency idempotency;

    Deposits(DepositStore deposits, BankAccounts accounts, Ledger ledger, Idempotency idempotency) {
        this.deposits = deposits;
        this.accounts = accounts;
        this.ledger = ledger;
        this.idempotency = idempotency;
    }

    List<DepositStore.Rate> rates() {
        return deposits.ratesOn(Vietnam.today());
    }

    Quote quote(Money principal, int termMonths) {
        Deposit d = plan(null, principal, termMonths, false, Vietnam.today(), null);
        Money interest = d.interestAtMaturity();
        return new Quote(principal, termMonths, d.rate(), d.maturesOn(), interest, principal.plus(interest));
    }

    @Transactional
    public DepositView open(UUID userId, String key, Money principal, int termMonths, boolean renews) {
        record Request(Money principal, int termMonths, boolean renews) {
        }
        return idempotency.run(userId, "POST /savings", key, new Request(principal, termMonths, renews), DepositView.class, () -> {
            Deposit d = plan(userId, principal, termMonths, renews, Vietnam.today(), null);
            UUID savings = savingsAccount(d);
            if (!ledger.tryPost(reference(d), OPENING, List.of(
                    Posting.debit(accounts.ofUser(userId).id(), principal), Posting.credit(savings, principal)))) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds", "There is not enough available money");
            }
            deposits.insert(d);
            return view(d.id());
        });
    }

    List<DepositView> ofUser(UUID userId) {
        return deposits.ofUser(userId).stream().map(d -> DepositView.of(d, Vietnam.today())).toList();
    }

    DepositView get(UUID userId, UUID id) {
        return DepositView.of(own(userId, deposits.find(id)), Vietnam.today());
    }

    @Transactional
    public DepositView setRenews(UUID userId, UUID id, boolean renews) {
        requireOpen(own(userId, deposits.findForUpdate(id)));
        deposits.setRenews(id, renews);
        return view(id);
    }

    /** Before the term ends only the low rate is paid. On the last day or later it is a normal payout. */
    @Transactional
    public DepositView closeNow(UUID userId, UUID id) {
        Deposit d = requireOpen(own(userId, deposits.findForUpdate(id)));
        LocalDate today = Vietnam.today();
        if (today.isBefore(d.maturesOn())) {
            payOut(d, Interest.of(d.money(), Interest.EARLY_RATE, d.openedOn(), today), Deposit.Status.CLOSED_EARLY, today);
        } else {
            payOut(d, d.interestAtMaturity(), Deposit.Status.PAID_OUT, d.maturesOn());
        }
        return view(id);
    }

    /** Safe to call twice: only an open deposit is touched, and the row stays locked until the money has moved. */
    @Transactional
    public void mature(UUID id) {
        Deposit d = deposits.findForUpdate(id).orElseThrow();
        if (d.status() != Deposit.Status.OPEN || Vietnam.today().isBefore(d.maturesOn())) {
            return;
        }
        if (d.renews()) {
            renew(d);
        } else {
            payOut(d, d.interestAtMaturity(), Deposit.Status.PAID_OUT, d.maturesOn());
        }
    }

    /** The next term starts on the day the last one ended, even when the worker was down on that day. */
    private void renew(Deposit d) {
        Money interest = d.interestAtMaturity();
        if (interest.amount().signum() > 0) {
            ledger.post(reference(d), INTEREST, List.of(
                    Posting.debit(interestExpense(d), interest), Posting.credit(savingsAccount(d), interest)));
        }
        deposits.close(d.id(), Deposit.Status.RENEWED, interest, d.maturesOn());
        deposits.insert(plan(d.userId(), d.money().plus(interest), d.termMonths(), true, d.maturesOn(), d.id()));
    }

    private void payOut(Deposit d, Money interest, Deposit.Status status, LocalDate day) {
        List<Posting> postings = new ArrayList<>();
        postings.add(Posting.debit(savingsAccount(d), d.money()));
        if (interest.amount().signum() > 0) {
            postings.add(Posting.debit(interestExpense(d), interest));
        }
        postings.add(Posting.credit(accounts.ofUser(d.userId()).id(), d.money().plus(interest)));
        ledger.post(reference(d), PAYOUT, postings);
        deposits.close(d.id(), status, interest, day);
    }

    private Deposit plan(UUID userId, Money principal, int termMonths, boolean renews, LocalDate from, UUID renewedFrom) {
        BigDecimal rate = deposits.ratesOn(from).stream().filter(r -> r.termMonths() == termMonths).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "term_not_offered", "There is no such term"))
                .rate();
        return new Deposit(UUID.randomUUID(), userId, principal.amount(), principal.currency(), termMonths, rate, from,
                from.plusMonths(termMonths), renews, Deposit.Status.OPEN, null, null, renewedFrom);
    }

    private UUID savingsAccount(Deposit d) {
        return ledger.openIfMissing(Ledger.OwnerType.CUSTOMER, d.userId(), AccountKind.CUSTOMER_SAVINGS, d.currency());
    }

    private UUID interestExpense(Deposit d) {
        return ledger.systemAccount(AccountKind.INTEREST_EXPENSE, d.currency());
    }

    private DepositView view(UUID id) {
        return DepositView.of(deposits.find(id).orElseThrow(), Vietnam.today());
    }

    private static Deposit requireOpen(Deposit d) {
        if (d.status() != Deposit.Status.OPEN) {
            throw new ApiException(HttpStatus.CONFLICT, "deposit_closed", "This deposit is already closed");
        }
        return d;
    }

    private static Deposit own(UUID userId, Optional<Deposit> deposit) {
        return deposit.filter(d -> d.userId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "deposit_not_found", "No deposit has this id"));
    }

    private static Reference reference(Deposit d) {
        return new Reference(Reference.Type.SAVINGS_DEPOSIT, d.id());
    }
}
