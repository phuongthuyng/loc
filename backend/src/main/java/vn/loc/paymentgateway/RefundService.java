package vn.loc.paymentgateway;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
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
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.offers.Offers;
import vn.loc.paymentgateway.PaymentAttempt.Method;
import vn.loc.paylater.PayLater;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

/** Gives money back from the shop's wallet. The fee already taken is not returned. */
@Service
class RefundService implements BankOrderHandler {

    record Command(String paymentId, Money money, String reason) {
    }

    private static final String PURPOSE = "REFUND";
    private static final Logger log = LoggerFactory.getLogger(RefundService.class);

    private final RefundStore refunds;
    private final PaymentStore payments;
    private final SettlementStore settlements;
    private final Merchants merchants;
    private final Ledger ledger;
    private final Offers offers;
    private final PayLater payLater;
    private final GatewayEvents events;
    private final Idempotency idempotency;
    private final GatewayProperties properties;

    RefundService(RefundStore refunds, PaymentStore payments, SettlementStore settlements, Merchants merchants, Ledger ledger,
            Offers offers, PayLater payLater, GatewayEvents events, Idempotency idempotency, GatewayProperties properties) {
        this.refunds = refunds;
        this.payments = payments;
        this.settlements = settlements;
        this.merchants = merchants;
        this.ledger = ledger;
        this.offers = offers;
        this.payLater = payLater;
        this.events = events;
        this.idempotency = idempotency;
        this.properties = properties;
    }

    @Transactional
    public PaymentViews.RefundView create(Caller caller, String key, Command command) {
        return idempotency.run(caller.merchantId(), "POST /refunds", key, command, PaymentViews.RefundView.class, () -> {
            Payment payment = payments.findForUpdate(PublicId.PAYMENT.parse(command.paymentId()))
                    .filter(p -> p.merchantId().equals(caller.merchantId())).orElseThrow(PublicId.PAYMENT::notFound);
            return PaymentViews.refund(payment, start(payment, caller, command));
        });
    }

    private Refund start(Payment payment, Caller caller, Command command) {
        if (payment.status() != Payment.Status.SUCCEEDED) {
            throw new ApiException(HttpStatus.CONFLICT, "payment_not_paid", "Only a paid order can be refunded");
        }
        Money left = PaymentViews.refundable(payment, refunds.ofPayment(payment.id()));
        if (command.money().amount().compareTo(left.amount()) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID,
                    "At most " + left.amount().toPlainString() + " can still be refunded");
        }
        UUID wallet = merchants.get(payment.merchantId()).walletAccountId();
        PaymentAttempt paidBy = payments.paidAttempt(payment.id());
        Refund refund = refunds.insert(payment.id(), Crypto.newReference("RF"), command.money(), command.reason(), caller);
        List<Posting> credits = paidBy.method() == Method.LOC ? toPayer(payment, paidBy, refund.money()) : List.of();
        if (!credits.isEmpty()) {
            ledger.lock(Stream.concat(Stream.of(wallet), credits.stream().map(Posting::accountId)).toList());
        }
        if (!ledger.tryHold(reference(refund), wallet, refund.money())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "wallet_insufficient",
                    "The shop's wallet does not have enough money");
        }
        if (paidBy.method() == Method.LOC) {
            finish(payment, refund, wallet, credits);
        } else {
            events.refundRequested(refund.id());
        }
        return refunds.find(refund.id()).orElseThrow();
    }

    @Override
    public BankOrder.Kind kind() {
        return BankOrder.Kind.REFUND;
    }

    @Override
    public String requestedEvent() {
        return GatewayEvents.REFUND_REQUESTED;
    }

    @Override
    public Map<String, Duration> patience() {
        return Map.of(PROCESSING, properties.answerTimeout());
    }

    @Override
    public BankOrder order(UUID id) {
        Refund refund = refunds.find(id).orElseThrow();
        return BankOrder.refund(refund.reference(), refund.money(), payments.paidAttempt(refund.paymentId()).reference());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome apply(UUID id, BankReply reply, Source source) {
        Refund refund = refunds.findForUpdate(id);
        if (source == Source.BANK_REPLY || source == Source.BANK_CHECK) {
            refunds.logBankCall(id, source == Source.BANK_REPLY ? "SEND" : "QUERY", reply.result());
        }
        return switch (reply.result()) {
            case SUCCEEDED -> succeed(refund);
            case REJECTED -> fail(refund, reply.failureCode() == null ? "BANK_REJECTED" : reply.failureCode());
            case NO_ANSWER -> {
                if (refund.status() != BankOrderStatus.PROCESSING) {
                    yield Outcome.IGNORED;
                }
                refunds.move(refund, BankOrderStatus.UNKNOWN, null);
                yield Outcome.APPLIED;
            }
            case ACCEPTED, NOT_FOUND -> Outcome.IGNORED;
        };
    }

    private Outcome succeed(Refund refund) {
        if (!refund.status().isOpen()) {
            return refund.status() == BankOrderStatus.FAILED ? needsReview(refund, "SUCCEEDED") : Outcome.IGNORED;
        }
        Payment payment = payments.find(refund.paymentId()).orElseThrow();
        finish(payment, refund, merchants.get(payment.merchantId()).walletAccountId(),
                List.of(Posting.credit(ledger.systemAccount(AccountKind.CUSTOMER_PAYABLE, refund.currency()), refund.money())));
        return Outcome.APPLIED;
    }

    private Outcome fail(Refund refund, String failureCode) {
        if (!refund.status().isOpen()) {
            return refund.status() == BankOrderStatus.SUCCEEDED ? needsReview(refund, "REJECTED") : Outcome.IGNORED;
        }
        ledger.release(reference(refund));
        refunds.move(refund, BankOrderStatus.FAILED, failureCode);
        Payment payment = payments.find(refund.paymentId()).orElseThrow();
        settlements.returnRefund(payment.merchantId(), refund);
        events.refund(GatewayEvents.REFUND_FAILED, payment, refund, BankOrderStatus.FAILED);
        return Outcome.APPLIED;
    }

    /** An order that was bought on credit lowers the debt first. */
    private List<Posting> toPayer(Payment payment, PaymentAttempt paidBy, Money money) {
        List<Posting> debt = payLater.refund(payment.id(), money);
        return debt.isEmpty() ? List.of(Posting.credit(paidBy.payerAccountId(), money)) : debt;
    }

    private void finish(Payment payment, Refund refund, UUID wallet, List<Posting> credits) {
        ledger.capture(reference(refund), PURPOSE,
                Stream.concat(Stream.of(Posting.debit(wallet, refund.money())), credits.stream()).toList());
        refunds.move(refund, BankOrderStatus.SUCCEEDED, null);
        offers.undo(payment.id());
        events.refund(GatewayEvents.REFUND_SUCCEEDED, payment, refund, BankOrderStatus.SUCCEEDED);
    }

    private static Outcome needsReview(Refund refund, String bankSays) {
        log.error("Refund {} is {} but the bank says {}", refund.reference(), refund.status(), bankSays);
        return Outcome.NEEDS_REVIEW;
    }

    private static Reference reference(Refund refund) {
        return new Reference(Reference.Type.REFUND, refund.id());
    }
}
