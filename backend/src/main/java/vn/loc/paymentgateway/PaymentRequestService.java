package vn.loc.paymentgateway;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.paymentgateway.Merchants.Merchant;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

@Service
class PaymentRequestService {

    record Command(String orderId, Money money, String description, String returnUrl) {
    }

    private static final Logger log = LoggerFactory.getLogger(PaymentRequestService.class);

    private final PaymentStore payments;
    private final Merchants merchants;
    private final PaymentViews views;
    private final Idempotency idempotency;
    private final GatewayEvents events;

    PaymentRequestService(PaymentStore payments, Merchants merchants, PaymentViews views, Idempotency idempotency,
            GatewayEvents events) {
        this.payments = payments;
        this.merchants = merchants;
        this.views = views;
        this.idempotency = idempotency;
        this.events = events;
    }

    @Transactional
    public PaymentViews.ForShop create(Caller caller, String key, Command command) {
        Merchant merchant = merchants.requireActive(caller.merchantId());
        return idempotency.run(merchant.id(), "POST /payment-requests", key, command, PaymentViews.ForShop.class,
                () -> views.forShop(open(merchant, command)));
    }

    /** An order keeps one payment. Asking again after it ran out of time gives the same payment more time. */
    private Payment open(Merchant merchant, Command command) {
        OffsetDateTime expiresAt = OffsetDateTime.now().plusMinutes(merchant.paymentMinutes());
        UUID id = UUID.randomUUID();
        if (payments.insert(id, merchant.id(), command.orderId(), command.description(), command.money(),
                command.returnUrl(), expiresAt)) {
            return payments.find(id).orElseThrow();
        }
        Payment existing = payments.ofOrderForUpdate(merchant.id(), command.orderId());
        if (!existing.isOver() || !existing.money().equals(command.money())) {
            throw new ApiException(HttpStatus.CONFLICT, "order_exists", "This order already has a payment request");
        }
        payments.reopen(existing.id(), expiresAt);
        return payments.find(existing.id()).orElseThrow();
    }

    @Transactional
    public void expire(UUID id) {
        Payment payment = payments.findForUpdate(id).orElseThrow();
        // Looked at again now that the payment is locked: a try may have started, or the shop may have added time.
        boolean trying = payments.lastAttempt(id).filter(a -> a.status().isOpen()).isPresent();
        if (payment.status() == Payment.Status.PENDING && payment.isOver() && !trying) {
            payments.markExpired(id);
            events.payment(GatewayEvents.PAYMENT_FAILED, payment, Payment.Status.EXPIRED);
            log.info("Payment {} expired", id);
        }
    }
}
