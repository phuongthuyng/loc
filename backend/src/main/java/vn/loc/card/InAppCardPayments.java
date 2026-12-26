package vn.loc.card;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.card.Card.Rule;
import vn.loc.card.CardPayment.Status;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

/** Orders of Lộc's own shops, paid with a card inside the app. They never leave Lộc, but the rules of the card still count. */
@Service
public class InAppCardPayments {

    /** Hundredths of the payment that the customer gets back. */
    private static final BigDecimal CASHBACK = new BigDecimal("0.01");
    private static final String SHOPPING = "5399";

    private final CardStore cards;
    private final CardPaymentStore payments;

    InAppCardPayments(CardStore cards, CardPaymentStore payments) {
        this.cards = cards;
        this.payments = payments;
    }

    /**
     * Records a payment whose money the caller takes from the account in the same transaction.
     *
     * @return the cashback for it
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Money pay(UUID userId, UUID cardId, String reference, String shop, Money money) {
        Card card = cards.findForUpdate(cardId).filter(c -> c.userId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "card_not_found", "No card has this id"));
        Rule rule = card.rules().get(Channel.ONLINE);
        if (card.status() != Card.Status.ACTIVE || card.expiresOn().isBefore(Vietnam.today()) || !rule.enabled()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "card_not_usable", "This card cannot pay online now");
        }
        BigDecimal used = payments.usedSince(cardId, Channel.ONLINE, Vietnam.startOf(Vietnam.today()));
        if (used.add(money.amount()).compareTo(rule.dailyLimit()) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "card_over_limit", "The daily limit of the card is used up");
        }
        UUID id = UUID.randomUUID();
        payments.insert(new CardPayment(id, cardId, reference, Channel.ONLINE, shop, SHOPPING, money.amount(), money.currency(),
                Status.AUTHORIZED, null, null, BigDecimal.ZERO, null));
        payments.capture(id, money.amount());
        return new Money(money.amount().multiply(CASHBACK).setScale(money.amount().scale(), RoundingMode.DOWN), money.currency());
    }
}
