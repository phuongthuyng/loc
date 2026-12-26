package vn.loc.billing;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler;
import vn.loc.bank.BankOrderStatus;
import vn.loc.bank.BankReply;
import vn.loc.billing.Bill.Period;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.offers.Offers;
import vn.loc.offers.Offers.Purchase;
import vn.loc.offers.Offers.Scope;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;
import vn.loc.wallet.Wallets;

/**
 * Pays companies through the bank. The money is held until the bank confirms, so a company that refuses never costs the
 * customer anything.
 */
@Service
public class ServicePayments implements BankOrderHandler {

    private static final String PURPOSE = "SERVICE_PAYMENT";
    private static final Logger log = LoggerFactory.getLogger(ServicePayments.class);

    record View(UUID id, UUID billId, UUID periodId, Provider.Category category, String provider, String providerName,
            String customerCode, String customerName, LocalDate month, Money money, Money discount, Money paid, PaySource source,
            boolean automatic, String reference, BankOrderStatus status, String failureCode, OffsetDateTime createdAt) {
    }

    /** For the modules that look at a customer's spending. */
    public record Paid(UUID id, UUID userId, String receiver, String customerCode, boolean topUp, boolean automatic, Money money,
            BankOrderStatus status, OffsetDateTime at) {
    }

    private final JdbcClient jdbc;
    private final BillStore bills;
    private final Wallets wallets;
    private final Offers offers;
    private final Ledger ledger;
    private final BillEvents events;
    private final Idempotency idempotency;
    private final BillingProperties properties;

    ServicePayments(JdbcClient jdbc, BillStore bills, Wallets wallets, Offers offers, Ledger ledger, BillEvents events,
            Idempotency idempotency, BillingProperties properties) {
        this.jdbc = jdbc;
        this.bills = bills;
        this.wallets = wallets;
        this.offers = offers;
        this.ledger = ledger;
        this.events = events;
        this.idempotency = idempotency;
        this.properties = properties;
    }

    /** @param voucher null for none */
    @Transactional
    public View payBill(UUID userId, String key, UUID periodId, PaySource source, String voucher) {
        record Request(UUID periodId, PaySource source, String voucher) {
        }
        return idempotency.run(userId, "POST /bills/payments", key, new Request(periodId, source, voucher), View.class,
                () -> view(payPeriod(userId, periodId, source, voucher, false)));
    }

    /** Pays a period on the terms the customer has set up before. */
    @Transactional
    public void payAutomatically(UUID userId, UUID periodId, PaySource source) {
        payPeriod(userId, periodId, source, null, true);
    }

    @Transactional
    public View topUpPhone(UUID userId, String key, String phone, Money money, PaySource source) {
        record Request(String phone, Money money, PaySource source) {
        }
        return idempotency.run(userId, "POST /phone-top-ups", key, new Request(phone, money, source), View.class, () -> {
            Provider carrier = Provider.ofPhone(phone).orElseThrow(() ->
                    new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "carrier_unknown", "No carrier uses this number"));
            Purchase purchase = new Purchase(Scope.PHONE_TOP_UP, carrier.displayName, money, source);
            return view(start(userId, null, carrier, phone, null, purchase, offers.automatic(purchase).orElse(null), false));
        });
    }

    private ServicePayment payPeriod(UUID userId, UUID periodId, PaySource source, String voucher, boolean automatic) {
        Period period = bills.periodForUpdate(periodId).orElseThrow(BillService::notFound);
        Bill bill = bills.find(period.billId()).filter(b -> b.userId().equals(userId)).orElseThrow(BillService::notFound);
        if (period.status() != Period.Status.DUE) {
            throw new ApiException(HttpStatus.CONFLICT, "bill_paid", "This bill is already paid or being paid");
        }
        ServicePayment payment = start(userId, periodId, bill.provider(), bill.customerCode(), bill.customerName(),
                new Purchase(Scope.BILL, bill.provider().displayName, period.money(), source), voucher, automatic);
        bills.setStatus(periodId, Period.Status.PAYING);
        return payment;
    }

    private ServicePayment start(UUID userId, UUID periodId, Provider provider, String code, String name, Purchase purchase,
            String voucher, boolean automatic) {
        UUID id = UUID.randomUUID();
        Money zero = new Money(BigDecimal.ZERO, purchase.money().currency());
        Money discount = voucher == null ? zero : offers.use(userId, id, voucher, purchase);
        UUID payer = wallets.accountId(userId, purchase.source());
        jdbc.sql("""
                INSERT INTO service_payments (id, user_id, period_id, provider, customer_code, customer_name, amount, discount, currency,
                    source, payer_account_id, automatic, reference, status)
                VALUES (:id, :user, :period, :provider, :code, :name, :amount, :discount, :currency, :source, :payer, :automatic,
                    :reference, 'PROCESSING')""")
                .param("id", id).param("user", userId).param("period", periodId).param("provider", provider.name()).param("code", code)
                .param("name", name).param("amount", purchase.money().amount()).param("discount", discount.amount())
                .param("currency", purchase.money().currency()).param("source", purchase.source().name()).param("payer", payer)
                .param("automatic", automatic).param("reference", Crypto.newReference("HD")).update();
        ServicePayment payment = get(id);
        if (!ledger.tryHold(reference(payment), payer, payment.paid())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds", "There is not enough available money");
        }
        events.publish(BillEvents.PAYMENT_REQUESTED, id);
        return payment;
    }

    Optional<View> find(UUID userId, UUID id) {
        return jdbc.sql("SELECT * FROM service_payments WHERE id = :id AND user_id = :user").param("id", id).param("user", userId)
                .query(ServicePayment.class).optional().map(this::view);
    }

    List<View> latest(UUID userId, int limit) {
        return jdbc.sql("SELECT * FROM service_payments WHERE user_id = :user ORDER BY created_at DESC LIMIT :limit")
                .param("user", userId).param("limit", limit).query(ServicePayment.class).list().stream().map(this::view).toList();
    }

    public Optional<Paid> paid(UUID id) {
        return jdbc.sql("SELECT * FROM service_payments WHERE id = :id").param("id", id).query(ServicePayment.class).optional()
                .map(p -> new Paid(p.id(), p.userId(), p.provider().displayName, p.customerCode(), p.periodId() == null, p.automatic(),
                        p.paid(), p.status(), p.createdAt()));
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.SERVICE_PAYMENT;
    }

    @Override
    public String requestedEvent() {
        return BillEvents.PAYMENT_REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(PROCESSING, properties.answerTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        ServicePayment payment = get(id);
        return BankOrder.servicePayment(payment.reference(), payment.money(), payment.provider().name(), payment.customerCode(),
                payment.customerName());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        ServicePayment payment = jdbc.sql("SELECT * FROM service_payments WHERE id = :id FOR UPDATE").param("id", id)
                .query(ServicePayment.class).single();
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(payment);
            case REJECTED -> fail(payment, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode());
            case NO_ANSWER -> payment.status() == BankOrderStatus.PROCESSING
                    ? move(payment, BankOrderStatus.UNKNOWN, null) : Outcome.IGNORED;
            case ACCEPTED, NOT_FOUND -> Outcome.IGNORED;
        };
    }

    private Outcome succeed(ServicePayment payment) {
        if (!payment.status().isOpen()) {
            return payment.status() == BankOrderStatus.FAILED ? needsReview(payment, "SUCCEEDED") : Outcome.IGNORED;
        }
        List<Posting> postings = new ArrayList<>();
        postings.add(Posting.debit(payment.payerAccountId(), payment.paid()));
        if (payment.discount().signum() > 0) {
            postings.add(Posting.debit(ledger.systemAccount(AccountKind.REWARD_EXPENSE, payment.currency()),
                    new Money(payment.discount(), payment.currency())));
        }
        postings.add(Posting.credit(ledger.systemAccount(AccountKind.BANK_PAYABLE, payment.currency()), payment.money()));
        ledger.capture(reference(payment), PURPOSE, postings);
        if (payment.periodId() != null) {
            bills.setStatus(payment.periodId(), Period.Status.PAID);
        }
        events.publish(BillEvents.PAYMENT_SUCCEEDED, payment.id());
        return move(payment, BankOrderStatus.SUCCEEDED, null);
    }

    private Outcome fail(ServicePayment payment, String failureCode) {
        if (!payment.status().isOpen()) {
            return payment.status() == BankOrderStatus.SUCCEEDED ? needsReview(payment, "REJECTED") : Outcome.IGNORED;
        }
        ledger.release(reference(payment));
        offers.undo(payment.id());
        if (payment.periodId() != null) {
            bills.setStatus(payment.periodId(), Period.Status.DUE);
        }
        events.publish(BillEvents.PAYMENT_FAILED, payment.id());
        return move(payment, BankOrderStatus.FAILED, failureCode);
    }

    private Outcome move(ServicePayment payment, BankOrderStatus to, String failureCode) {
        jdbc.sql("""
                UPDATE service_payments SET status = :to, failure_code = :failure, updated_at = now(),
                    next_check_at = CASE WHEN :to = 'UNKNOWN' THEN now() END
                WHERE id = :id""").param("to", to.name()).param("failure", failureCode).param("id", payment.id()).update();
        return Outcome.APPLIED;
    }

    private static Outcome needsReview(ServicePayment payment, String bankSays) {
        log.error("Payment {} is {} but the bank says {}", payment.reference(), payment.status(), bankSays);
        return Outcome.NEEDS_REVIEW;
    }

    private ServicePayment get(UUID id) {
        return jdbc.sql("SELECT * FROM service_payments WHERE id = :id").param("id", id).query(ServicePayment.class).single();
    }

    private View view(ServicePayment p) {
        Period period = p.periodId() == null ? null : bills.period(p.periodId()).orElseThrow();
        return new View(p.id(), period == null ? null : period.billId(), p.periodId(), p.provider().category, p.provider().name(),
                p.provider().displayName, p.customerCode(), p.customerName(), period == null ? null : period.month(), p.money(),
                new Money(p.discount(), p.currency()), p.paid(), p.source(), p.automatic(), p.reference(), p.status(), p.failureCode(),
                p.createdAt());
    }

    private static Reference reference(ServicePayment payment) {
        return new Reference(Reference.Type.SERVICE_PAYMENT, payment.id());
    }
}
