package vn.loc.card;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.card.CardPayment.DeclineReason;
import vn.loc.shared.Money;

@Repository
class CardPaymentStore {

    record View(UUID id, String merchantName, Channel channel, CardPayment.Status status, DeclineReason declineReason,
            Money money, Money refunded, OffsetDateTime createdAt) {
    }

    private final JdbcClient jdbc;

    CardPaymentStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void insert(CardPayment p) {
        jdbc.sql("""
                INSERT INTO card_payments (id, card_id, network_ref, channel, merchant_name, category_code, amount, currency, status,
                    decline_reason)
                VALUES (:id, :card, :ref, :channel, :merchant, :category, :amount, :currency, :status, :reason)""")
                .param("id", p.id()).param("card", p.cardId()).param("ref", p.networkRef()).param("channel", p.channel().name())
                .param("merchant", p.merchantName()).param("category", p.categoryCode()).param("amount", p.amount())
                .param("currency", p.currency()).param("status", p.status().name())
                .param("reason", p.declineReason() == null ? null : p.declineReason().name()).update();
    }

    Optional<CardPayment> find(UUID id) {
        return jdbc.sql("SELECT * FROM card_payments WHERE id = :id").param("id", id).query(CardPayment.class).optional();
    }

    Optional<CardPayment> byNetworkRef(String networkRef) {
        return jdbc.sql("SELECT * FROM card_payments WHERE network_ref = :ref").param("ref", networkRef)
                .query(CardPayment.class).optional();
    }

    Optional<CardPayment> byNetworkRefForUpdate(String networkRef) {
        return jdbc.sql("SELECT * FROM card_payments WHERE network_ref = :ref FOR UPDATE").param("ref", networkRef)
                .query(CardPayment.class).optional();
    }

    /** What the card has used on one channel since a moment. Money that went back does not count. */
    BigDecimal usedSince(UUID cardId, Channel channel, OffsetDateTime from) {
        return jdbc.sql("""
                SELECT coalesce(sum(coalesce(captured_amount, amount)), 0) FROM card_payments
                WHERE card_id = :card AND channel = :channel AND status IN ('AUTHORIZED', 'CAPTURED') AND created_at >= :from""")
                .param("card", cardId).param("channel", channel.name()).param("from", from).query(BigDecimal.class).single();
    }

    void capture(UUID id, BigDecimal amount) {
        move(id, "status = 'CAPTURED', captured_amount = :amount", amount);
    }

    void release(UUID id) {
        move(id, "status = 'RELEASED'", BigDecimal.ZERO);
    }

    private void move(UUID id, String change, BigDecimal amount) {
        int moved = jdbc.sql("UPDATE card_payments SET " + change + ", updated_at = now() WHERE id = :id AND status = 'AUTHORIZED'")
                .param("id", id).param("amount", amount).update();
        if (moved != 1) {
            throw new IllegalStateException("card payment " + id + " is no longer open");
        }
    }

    boolean isRefunded(String refundRef) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM card_refunds WHERE network_ref = :ref)").param("ref", refundRef)
                .query(Boolean.class).single();
    }

    /** Returns false when this refund was already booked. */
    boolean addRefund(UUID id, UUID paymentId, String networkRef, BigDecimal amount) {
        int inserted = jdbc.sql("""
                INSERT INTO card_refunds (id, payment_id, network_ref, amount) VALUES (:id, :payment, :ref, :amount)
                ON CONFLICT (network_ref) DO NOTHING""")
                .param("id", id).param("payment", paymentId).param("ref", networkRef).param("amount", amount).update();
        if (inserted == 1) {
            jdbc.sql("UPDATE card_payments SET refunded_amount = refunded_amount + :amount, updated_at = now() WHERE id = :id")
                    .param("amount", amount).param("id", paymentId).update();
        }
        return inserted == 1;
    }

    List<String> heldBefore(OffsetDateTime moment) {
        return jdbc.sql("SELECT network_ref FROM card_payments WHERE status = 'AUTHORIZED' AND created_at < :moment ORDER BY created_at LIMIT 100")
                .param("moment", moment).query(String.class).list();
    }

    List<View> ofCard(UUID cardId, int limit) {
        return jdbc.sql("SELECT * FROM card_payments WHERE card_id = :card ORDER BY created_at DESC LIMIT :limit")
                .param("card", cardId).param("limit", limit).query(CardPayment.class).list().stream()
                .map(p -> new View(p.id(), p.merchantName(), p.channel(), p.status(), p.declineReason(),
                        new Money(p.capturedAmount() == null ? p.amount() : p.capturedAmount(), p.currency()),
                        new Money(p.refundedAmount(), p.currency()), p.createdAt()))
                .toList();
    }
}
