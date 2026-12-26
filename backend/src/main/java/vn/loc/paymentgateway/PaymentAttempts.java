package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrder;
import vn.loc.bank.BankOrderHandler;
import vn.loc.bank.BankOrderStatus;
import vn.loc.bank.BankReply;
import vn.loc.card.InAppCardPayments;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.offers.Offers;
import vn.loc.offers.Offers.Purchase;
import vn.loc.offers.Offers.Scope;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.paymentgateway.PaymentAttempt.Method;
import vn.loc.paylater.PayLater;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.wallet.Wallets;

/** Each try to pay an order. Many may fail, one may succeed, and money that arrives beyond that is owed back. */
@Service
class PaymentAttempts implements BankOrderHandler {

    static final String INSUFFICIENT_FUNDS = "INSUFFICIENT_FUNDS";
    private static final String PAYMENT = "PAYMENT";
    private static final String SURPLUS = "SURPLUS";
    private static final Logger log = LoggerFactory.getLogger(PaymentAttempts.class);

    private final PaymentStore payments;
    private final Merchants merchants;
    private final Wallets wallets;
    private final Offers offers;
    private final PayLater payLater;
    private final InAppCardPayments cards;
    private final Ledger ledger;
    private final GatewayEvents events;
    private final Idempotency idempotency;
    private final GatewayProperties properties;

    PaymentAttempts(PaymentStore payments, Merchants merchants, Wallets wallets, Offers offers, PayLater payLater,
            InAppCardPayments cards, Ledger ledger, GatewayEvents events, Idempotency idempotency, GatewayProperties properties) {
        this.payments = payments;
        this.merchants = merchants;
        this.wallets = wallets;
        this.offers = offers;
        this.payLater = payLater;
        this.cards = cards;
        this.ledger = ledger;
        this.events = events;
        this.idempotency = idempotency;
        this.properties = properties;
    }

    /** @param payer null for a QR code */
    @Transactional
    public PaymentViews.Attempt start(UUID paymentId, String key, Method method, Payer payer) {
        Payment payment = payments.findForUpdate(paymentId).orElseThrow(PublicId.PAYMENT::notFound);
        record Request(Method method, Payer payer) {
        }
        return idempotency.run(paymentId, "POST /payments/attempts", key, new Request(method, payer),
                PaymentViews.Attempt.class, () -> PaymentViews.attempt(payment, startNew(payment, method, payer)));
    }

    private PaymentAttempt startNew(Payment payment, Method method, Payer payer) {
        if (payment.status() == Payment.Status.SUCCEEDED) {
            throw new ApiException(HttpStatus.CONFLICT, "payment_paid", "This order is already paid");
        }
        if (payment.isOver()) {
            throw new ApiException(HttpStatus.CONFLICT, "payment_expired", "This payment request has expired");
        }
        if (payments.lastAttempt(payment.id()).filter(a -> a.status().isOpen()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "attempt_in_progress", "Wait for the result of the previous try");
        }
        Merchant merchant = merchants.requireActive(payment.merchantId());
        PaymentAttempt attempt = payments.addAttempt(payment.id(), method, Crypto.newReference("LOC"),
                method == Method.LOC ? payerAccount(payer) : null);
        if (method == Method.LOC && payer.installments() != null) {
            payLater(payment, attempt, merchant, payer);
        } else if (method == Method.LOC) {
            payInside(payment, attempt, merchant, payer);
        } else {
            events.attemptRequested(attempt.id());
        }
        return payments.attempt(attempt.id());
    }

    private UUID payerAccount(Payer payer) {
        return payer.installments() == null ? wallets.accountId(payer.userId(), payer.source()) : payLater.debtAccount(payer.userId());
    }

    private void payLater(Payment payment, PaymentAttempt attempt, Merchant merchant, Payer payer) {
        payLater.buy(payer.userId(), payment.id(), attempt.reference(), merchant.name(),
                payment.description() == null ? merchant.name() : payment.description(), payment.money(), payer.installments());
        ledger.post(reference(attempt), PAYMENT, postings(payment, merchant, attempt.payerAccountId()));
        finish(payment, attempt, merchant);
    }

    private void payInside(Payment payment, PaymentAttempt attempt, Merchant merchant, Payer payer) {
        List<Posting> postings = postings(payment, merchant, attempt.payerAccountId());
        ledger.lock(postings.stream().map(Posting::accountId).toList());
        if (ledger.tryHold(reference(attempt), attempt.payerAccountId(), payment.money())) {
            ledger.capture(reference(attempt), PAYMENT, postings);
            if (payer.cardId() != null) {
                offers.earn(payer.userId(), payment.id(),
                        cards.pay(payer.userId(), payer.cardId(), attempt.reference(), merchant.name(), payment.money()));
            }
            if (payer.voucher() != null) {
                offers.use(payer.userId(), payment.id(), payer.voucher(),
                        new Purchase(Scope.SHOP, merchant.name(), payment.money(), payer.source()));
            }
            finish(payment, attempt, merchant);
        } else {
            payments.moveAttempt(attempt, BankOrderStatus.FAILED, INSUFFICIENT_FUNDS);
        }
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.PAYMENT_ATTEMPT;
    }

    @Override
    public String requestedEvent() {
        return GatewayEvents.ATTEMPT_REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(PROCESSING, properties.answerTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        PaymentAttempt attempt = payments.attempt(id);
        return BankOrder.collection(attempt.reference(), payments.find(attempt.paymentId()).orElseThrow().money());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        Payment payment = payments.findForUpdate(payments.attempt(id).paymentId()).orElseThrow();
        PaymentAttempt attempt = payments.attempt(id);
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(payment, attempt);
            case REJECTED -> fail(attempt, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode());
            case NO_ANSWER -> attempt.status() == BankOrderStatus.PROCESSING
                    ? move(attempt, BankOrderStatus.UNKNOWN, null) : Outcome.IGNORED;
            case ACCEPTED, NOT_FOUND -> Outcome.IGNORED;
        };
    }

    @Override
    public void matched(UUID id) {
        payments.markReconciled(id);
    }

    private Outcome succeed(Payment payment, PaymentAttempt attempt) {
        if (attempt.status().isOpen()) {
            Merchant merchant = merchants.get(payment.merchantId());
            ledger.post(reference(attempt), PAYMENT, postings(payment, merchant, bankReceivable(payment)));
            finish(payment, attempt, merchant);
            return Outcome.APPLIED;
        }
        if (attempt.status() == BankOrderStatus.SUCCEEDED || ledger.isPosted(reference(attempt), SURPLUS)) {
            return Outcome.IGNORED;
        }
        // The bank said no and then yes. The order may be paid by another try, so this money goes back to the payer.
        ledger.post(reference(attempt), SURPLUS, List.of(
                Posting.debit(bankReceivable(payment), payment.money()),
                Posting.credit(ledger.systemAccount(AccountKind.CUSTOMER_PAYABLE, payment.currency()), payment.money())));
        log.warn("Money arrived for failed attempt {}, it is owed back to the payer", attempt.reference());
        return Outcome.SURPLUS;
    }

    private Outcome fail(PaymentAttempt attempt, String failureCode) {
        if (attempt.status().isOpen()) {
            return move(attempt, BankOrderStatus.FAILED, failureCode);
        }
        if (attempt.status() == BankOrderStatus.SUCCEEDED) {
            log.error("Attempt {} is SUCCEEDED but the bank says REJECTED", attempt.reference());
            return Outcome.NEEDS_REVIEW;
        }
        return Outcome.IGNORED;
    }

    private Outcome move(PaymentAttempt attempt, BankOrderStatus to, String failureCode) {
        payments.moveAttempt(attempt, to, failureCode);
        return Outcome.APPLIED;
    }

    private void finish(Payment payment, PaymentAttempt attempt, Merchant merchant) {
        payments.moveAttempt(attempt, BankOrderStatus.SUCCEEDED, null);
        payments.markPaid(payment.id(), merchant.feeRate(), fee(payment.money(), merchant.feeRate()));
        events.payment(GatewayEvents.PAYMENT_SUCCEEDED, payment, Payment.Status.SUCCEEDED);
    }

    /** The shop gets the amount minus the fee, booked in the same entry. */
    private List<Posting> postings(Payment payment, Merchant merchant, UUID payer) {
        Money fee = fee(payment.money(), merchant.feeRate());
        List<Posting> postings = new ArrayList<>();
        postings.add(Posting.debit(payer, payment.money()));
        postings.add(Posting.credit(merchant.walletAccountId(), payment.money().minus(fee)));
        if (fee.amount().signum() > 0) {
            postings.add(Posting.credit(ledger.systemAccount(AccountKind.FEE_REVENUE, payment.currency()), fee));
        }
        return postings;
    }

    static Money fee(Money money, BigDecimal rate) {
        BigDecimal fee = money.amount().multiply(rate).setScale(money.amount().scale(), RoundingMode.HALF_UP);
        return new Money(fee, money.currency());
    }

    private UUID bankReceivable(Payment payment) {
        return ledger.systemAccount(AccountKind.BANK_RECEIVABLE, payment.currency());
    }

    private static Reference reference(PaymentAttempt attempt) {
        return new Reference(Reference.Type.PAYMENT_ATTEMPT, attempt.id());
    }
}
