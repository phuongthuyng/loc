package vn.loc.billing;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.bank.BankOrderStatus;
import vn.loc.billing.Bill.Period;
import vn.loc.billing.BillStore.Autopay;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;
import vn.loc.wallet.PaySource;

/** The bills of a customer. Companies are asked outside a database transaction. */
@Service
public class BillService {

    record AutopayView(PaySource source, Bill.When when, Money max, LocalDate nextOn) {
    }

    record PeriodView(UUID id, LocalDate month, Money money, String used, LocalDate dueOn, Period.Status status) {

        static PeriodView of(Period p) {
            return new PeriodView(p.id(), p.month(), p.money(), p.used(), p.dueOn(), p.status());
        }
    }

    record BillView(UUID id, Provider.Category category, String provider, String providerName, String customerCode,
            String customerName, boolean reminds, AutopayView autopay, PeriodView period) {
    }

    record Overview(List<BillView> bills, List<ServicePayments.View> paid) {
    }

    /** A bill as other modules see it. */
    public record Summary(UUID userId, UUID billId, String receiver, Money money, LocalDate dueOn, LocalDate autopayOn, boolean reminds) {
    }

    private final BillStore bills;
    private final BillSource companies;
    private final ServicePayments payments;
    private final BillEvents events;
    private final TransactionTemplate transaction;

    BillService(BillStore bills, BillSource companies, ServicePayments payments, BillEvents events, TransactionTemplate transaction) {
        this.bills = bills;
        this.companies = companies;
        this.payments = payments;
        this.events = events;
        this.transaction = transaction;
    }

    BillView add(UUID userId, Provider provider, String customerCode) {
        if (provider.category == Provider.Category.PREPAID) {
            throw notFound();
        }
        BillSource.Bill found = companies.find(provider.name(), customerCode).orElseThrow(() ->
                new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "customer_code_unknown", "The company does not know this code"));
        UUID id = transaction.execute(status -> {
            UUID saved = bills.save(userId, provider, customerCode, found.customerName());
            bills.addPeriod(saved, found);
            return saved;
        });
        return view(own(userId, id));
    }

    Overview of(UUID userId) {
        return new Overview(bills.ofUser(userId).stream().map(this::view).toList(), payments.latest(userId, 50).stream()
                .filter(p -> p.billId() != null && p.status() == BankOrderStatus.SUCCEEDED).toList());
    }

    BillView get(UUID userId, UUID id) {
        return view(own(userId, id));
    }

    void remove(UUID userId, UUID id) {
        bills.remove(own(userId, id).id());
    }

    BillView setReminds(UUID userId, UUID id, boolean reminds) {
        bills.setReminds(own(userId, id).id(), reminds);
        return get(userId, id);
    }

    /** @param autopay null to turn it off */
    BillView setAutopay(UUID userId, UUID id, Autopay autopay) {
        bills.setAutopay(own(userId, id).id(), autopay);
        return get(userId, id);
    }

    List<UUID> toCheck() {
        return bills.notCheckedSince(Vietnam.today());
    }

    /** Asks the company once a day whether there is something new. */
    void check(UUID billId) {
        Optional<Bill> bill = bills.find(billId);
        if (bill.isEmpty()) {
            return;
        }
        Optional<BillSource.Bill> found = companies.find(bill.get().provider().name(), bill.get().customerCode());
        transaction.executeWithoutResult(status -> {
            found.ifPresent(f -> bills.addPeriod(billId, f));
            bills.checked(billId);
        });
    }

    List<Period> open() {
        return bills.openPeriods();
    }

    /** Tells the customer what is coming, and pays when that was agreed. */
    @Transactional
    public void handle(Period period, LocalDate today) {
        Bill bill = bills.get(period.billId());
        if (!bill.paysItself()) {
            if (bill.reminds() && !today.isBefore(period.dueOn().minusDays(3))) {
                tell(period, "due-soon", today);
            }
            return;
        }
        if (period.money().amount().compareTo(bill.autopayMax()) > 0) {
            tell(period, "autopay-too-high", today);
            return;
        }
        LocalDate payOn = bill.autopayOn(period);
        if (today.isBefore(payOn.minusDays(1))) {
            return;
        }
        tell(period, "autopay-tomorrow", today);
        // There is a night between the warning and the payment, also when the worker was down on the planned day.
        boolean warned = bills.toldOn(period.id(), "autopay-tomorrow").orElseThrow().isBefore(today);
        if (warned && !today.isBefore(payOn) && bills.toldOn(period.id(), "autopay-failed").isEmpty()) {
            try {
                payments.payAutomatically(bill.userId(), period.id(), bill.autopaySource());
            } catch (ApiException e) {
                throw new AutopayRefused(e);
            }
        }
    }

    static final class AutopayRefused extends RuntimeException {
        AutopayRefused(ApiException cause) {
            super(cause);
        }
    }

    @Transactional
    public void autopayFailed(UUID periodId, LocalDate today) {
        tell(bills.period(periodId).orElseThrow(), "autopay-failed", today);
    }

    private void tell(Period period, String kind, LocalDate today) {
        if (bills.addNotice(period.id(), kind, today)) {
            events.publish(BillEvents.BILL + kind, period.id());
        }
    }

    public Optional<Summary> summary(UUID periodId) {
        return bills.period(periodId).map(p -> {
            Bill bill = bills.get(p.billId());
            return new Summary(bill.userId(), bill.id(), bill.provider().displayName, p.money(), p.dueOn(),
                    bill.paysItself() ? bill.autopayOn(p) : null, bill.reminds());
        });
    }

    private BillView view(Bill b) {
        Optional<Period> latest = bills.latest(b.id());
        AutopayView autopay = !b.paysItself() ? null : new AutopayView(b.autopaySource(), b.autopayWhen(), Money.vnd(b.autopayMax()),
                latest.filter(p -> p.status() == Period.Status.DUE).map(b::autopayOn).orElse(null));
        return new BillView(b.id(), b.provider().category, b.provider().name(), b.provider().displayName, b.customerCode(),
                b.customerName(), b.reminds(), autopay, latest.map(PeriodView::of).orElse(null));
    }

    private Bill own(UUID userId, UUID id) {
        return bills.find(id).filter(b -> b.userId().equals(userId)).orElseThrow(BillService::notFound);
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "bill_not_found", "No bill has this id");
    }
}
