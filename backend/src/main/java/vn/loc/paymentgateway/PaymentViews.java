package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Component;
import vn.loc.bank.BankOrderStatus;
import vn.loc.shared.Money;

/** What shops and payers see. Amounts are plain numbers here, as in the published shop API. */
@Component
class PaymentViews {

    record ForShop(String id, String orderId, BigDecimal amount, String currency, String description, String status,
            BigDecimal feeAmount, BigDecimal refundableAmount, String checkoutUrl, OffsetDateTime expiresAt,
            OffsetDateTime paidAt, OffsetDateTime createdAt, Attempt lastAttempt, List<RefundView> refunds) {
    }

    record ForPayer(String id, String shopName, String orderId, BigDecimal amount, String currency, String description,
            String status, OffsetDateTime expiresAt, String returnUrl, Attempt lastAttempt) {
    }

    record Attempt(int number, String method, BankOrderStatus status, String reference, String qrContent,
            String failureCode) {
    }

    record RefundView(String id, String paymentId, String orderId, String reference, BigDecimal amount, String currency,
            String reason, BankOrderStatus status, String failureCode, OffsetDateTime createdAt) {
    }

    private final RefundStore refunds;
    private final PaymentStore payments;
    private final Merchants merchants;
    private final GatewayProperties properties;

    PaymentViews(RefundStore refunds, PaymentStore payments, Merchants merchants, GatewayProperties properties) {
        this.refunds = refunds;
        this.payments = payments;
        this.merchants = merchants;
        this.properties = properties;
    }

    ForShop forShop(Payment p) {
        List<Refund> list = refunds.ofPayment(p.id());
        String id = PublicId.PAYMENT.of(p.id());
        return new ForShop(id, p.orderCode(), p.money().amount(), p.currency(), p.description(), p.status().name(),
                p.feeAmount() == null ? null : new Money(p.feeAmount(), p.currency()).amount(),
                refundable(p, list).amount(), properties.checkoutUrl() + "/" + id, p.expiresAt(), p.paidAt(), p.createdAt(),
                lastAttempt(p), list.stream().map(r -> refund(p, r)).toList());
    }

    ForPayer forPayer(Payment p) {
        return new ForPayer(PublicId.PAYMENT.of(p.id()), merchants.get(p.merchantId()).name(), p.orderCode(),
                p.money().amount(), p.currency(), p.description(), p.status().name(), p.expiresAt(), p.returnUrl(),
                lastAttempt(p));
    }

    private Attempt lastAttempt(Payment p) {
        return payments.lastAttempt(p.id()).map(a -> attempt(p, a)).orElse(null);
    }

    static Attempt attempt(Payment p, PaymentAttempt a) {
        boolean scannable = a.method() == PaymentAttempt.Method.VIETQR && a.status().isOpen();
        return new Attempt(a.attemptNo(), a.method().name(), a.status(), a.reference(),
                scannable ? VietQr.payload(p.money(), a.reference()) : null, a.failureCode());
    }

    static RefundView refund(Payment p, Refund r) {
        return new RefundView(PublicId.REFUND.of(r.id()), PublicId.PAYMENT.of(p.id()), p.orderCode(), r.reference(),
                r.money().amount(), r.currency(), r.reason(), r.status(), r.failureCode(), r.createdAt());
    }

    /** Refunds that are still open count as given back, otherwise two of them could exceed the payment together. */
    static Money refundable(Payment payment, List<Refund> refunds) {
        Money left = payment.status() == Payment.Status.SUCCEEDED
                ? payment.money() : new Money(BigDecimal.ZERO, payment.currency());
        for (Refund refund : refunds) {
            if (refund.status() != BankOrderStatus.FAILED) {
                left = left.minus(refund.money());
            }
        }
        return left;
    }
}
