package vn.loc.paymentgateway;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import vn.loc.shared.Money;

/** Payments that customers made from their Lộc account, for the modules that look at a customer's spending. */
@Service
public class ShopPayments {

    /** @param net the amount without what was refunded */
    public record Paid(UUID id, UUID userId, String shopName, Money net, Instant paidAt) {
    }

    private final JdbcClient jdbc;

    ShopPayments(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
                SELECT p.id, a.user_id, m.name, p.amount, p.currency, p.paid_at,
                    coalesce((SELECT sum(r.amount) FROM refunds r WHERE r.payment_id = p.id AND r.status = 'SUCCEEDED'), 0) AS refunded
                FROM payments p
                JOIN payment_attempts t ON t.payment_id = p.id AND t.status = 'SUCCEEDED'
                JOIN bank_accounts a ON a.ledger_account_id = t.payer_account_id
                JOIN merchants m ON m.id = p.merchant_id
                WHERE p.id = :id""")
                .param("id", id(paymentId))
                .query((rs, n) -> new Paid(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class), rs.getString("name"),
                        new Money(rs.getBigDecimal("amount").subtract(rs.getBigDecimal("refunded")), rs.getString("currency")),
                        rs.getObject("paid_at", OffsetDateTime.class).toInstant()))
                .optional().filter(paid -> paid.net().amount().signum() > 0);
    }
}
