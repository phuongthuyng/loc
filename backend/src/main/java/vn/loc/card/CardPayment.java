package vn.loc.card;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import vn.loc.shared.Money;

/**
 * @param categoryCode the kind of shop, as a four-digit merchant category code
 * @param capturedAmount what the shop really took, null until then
 */
record CardPayment(UUID id, UUID cardId, String networkRef, Channel channel, String merchantName, String categoryCode,
        BigDecimal amount, String currency, Status status, DeclineReason declineReason, BigDecimal capturedAmount,
        BigDecimal refundedAmount, OffsetDateTime createdAt) {

    /** AUTHORIZED only holds the money. The shop takes it later, or never. */
    enum Status {
        AUTHORIZED, CAPTURED, RELEASED, DECLINED
    }

    enum DeclineReason {
        CARD_NOT_FOUND, CARD_NOT_ACTIVE, CARD_EXPIRED, WRONG_DETAILS, WRONG_PIN, CHANNEL_OFF, OVER_DAILY_LIMIT, INSUFFICIENT_FUNDS
    }

    Money money() {
        return new Money(amount, currency);
    }
}
