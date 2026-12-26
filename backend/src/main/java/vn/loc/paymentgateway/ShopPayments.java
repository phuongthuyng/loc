package vn.loc.paymentgateway;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.bank.BankOrderStatus;
import vn.loc.paymentgateway.PaymentAttempt.Method;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.wallet.PaySource;

/** Payments that customers made with Lộc, for the modules that look at a customer's spending. */
@Service
public class ShopPayments {

    /** @param net the amount without what was refunded */
    public record Paid(UUID id, UUID userId, String shopName, Money net, Instant paidAt) {
    }

    /** An order that waits to be paid. */
    public record Due(String shopName, String orderCode, Money money) {
    }

    private final JdbcClient jdbc;
    private final PaymentStore payments;
    private final PaymentAttempts attempts;
    private final Merchants merchants;

    ShopPayments(JdbcClient jdbc, PaymentStore payments, PaymentAttempts attempts, Merchants merchants) {
        this.jdbc = jdbc;
        this.payments = payments;
        this.attempts = attempts;
        this.merchants = merchants;
    }

    public Due due(String paymentId) {
        Payment payment = payments.find(id(paymentId)).orElseThrow(PublicId.PAYMENT::notFound);
        if (payment.status() == Payment.Status.SUCCEEDED) {
            throw new ApiException(HttpStatus.CONFLICT, "payment_paid", "This order is already paid");
        }
        if (payment.isOver()) {
            throw new ApiException(HttpStatus.CONFLICT, "payment_expired", "This payment request has expired");
        }
        return new Due(merchants.get(payment.merchantId()).name(), payment.orderCode(), payment.money());
    }

    /**
     * Pays for a customer whose PIN was checked before.
     *
     * @param installments null to pay from the account now
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void pay(String paymentId, String idempotencyKey, UUID userId, Integer installments) {
        if (attempts.start(id(paymentId), idempotencyKey, Method.LOC,
                new Payer(userId, PaySource.ACCOUNT, null, null, installments)).status() == BankOrderStatus.FAILED) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient_funds", "There is not enough available money");
        }
    }

    public static UUID id(String paymentId) {
        return PublicId.PAYMENT.parse(paymentId);
    }

    /**
     * Empty when the order was paid by QR code, which no customer of Lộc is known for, or was refunded in full.
     *
     * @param paymentId as in the events of the gateway
     */
    public Optional<Paid> find(String paymentId) {
        return jdbc.sql("""
                SELECT p.id, a.owner_id AS user_id, m.name, p.amount, p.currency, p.paid_at,
                    coalesce((SELECT sum(r.amount) FROM refunds r WHERE r.payment_id = p.id AND r.status = 'SUCCEEDED'), 0) AS refunded
                FROM payments p
                JOIN payment_attempts t ON t.payment_id = p.id AND t.status = 'SUCCEEDED'
                JOIN ledger_accounts a ON a.id = t.payer_account_id
                JOIN merchants m ON m.id = p.merchant_id
                WHERE p.id = :id""")
                .param("id", id(paymentId))
                .query((rs, n) -> new Paid(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("name"),
                        new Money(rs.getBigDecimal("amount").subtract(rs.getBigDecimal("refunded")), rs.getString("currency")),
                        rs.getObject("paid_at", OffsetDateTime.class).toInstant()))
                .optional().filter(paid -> paid.net().amount().signum() > 0);
    }
}
