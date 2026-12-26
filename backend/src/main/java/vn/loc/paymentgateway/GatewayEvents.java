package vn.loc.paymentgateway;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.loc.bank.BankOrderStatus;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;

@Component
class GatewayEvents {

    static final String ATTEMPT_REQUESTED = "payment-attempt.requested";
    static final String REFUND_REQUESTED = "refund.requested";
    static final String PAYMENT_SUCCEEDED = "payment.succeeded";
    /** The order ran out of time. One failed try is not reported, because the customer can still pay. */
    static final String PAYMENT_FAILED = "payment.failed";
    static final String REFUND_SUCCEEDED = "refund.succeeded";
    static final String REFUND_FAILED = "refund.failed";

    static final String SETTLEMENT_REQUESTED = "settlement.requested";
    static final String SETTLEMENT_PAID = "settlement.paid";
    static final String SETTLEMENT_FAILED = "settlement.failed";

    /** What the shop needs to know, copied at the moment it happened. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Payload(UUID merchantId, String orderId, String paymentId, String refundId, String settlementId, BigDecimal amount, String currency,
            String status) {
    }

    private record Request(UUID id) {
    }

    private final Outbox outbox;

    GatewayEvents(Outbox outbox) {
        this.outbox = outbox;
    }

    void attemptRequested(UUID attemptId) {
        outbox.append(Topics.PAYMENTS, ATTEMPT_REQUESTED, attemptId, new Request(attemptId));
    }

    void refundRequested(UUID refundId) {
        outbox.append(Topics.REFUNDS, REFUND_REQUESTED, refundId, new Request(refundId));
    }

    void settlementRequested(UUID settlementId) {
        outbox.append(Topics.SETTLEMENTS, SETTLEMENT_REQUESTED, settlementId, new Request(settlementId));
    }

    void settlement(String type, Settlement s, SettlementStatus status) {
        outbox.append(Topics.SETTLEMENTS, type, s.id(), new Payload(s.merchantId(), null, null, null,
                PublicId.SETTLEMENT.of(s.id()), s.money().amount(), s.currency(), status.name()));
    }

    void payment(String type, Payment p, Payment.Status status) {
        outbox.append(Topics.PAYMENTS, type, p.id(), new Payload(p.merchantId(), p.orderCode(),
                PublicId.PAYMENT.of(p.id()), null, null, p.money().amount(), p.currency(), status.name()));
    }

    void refund(String type, Payment p, Refund refund, BankOrderStatus status) {
        outbox.append(Topics.REFUNDS, type, refund.id(), new Payload(p.merchantId(), p.orderCode(),
                PublicId.PAYMENT.of(p.id()), PublicId.REFUND.of(refund.id()), null, refund.money().amount(), refund.currency(),
                status.name()));
    }
}
