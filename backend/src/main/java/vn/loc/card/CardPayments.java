package vn.loc.card;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.card.Card.Rule;
import vn.loc.card.CardPayment.DeclineReason;
import vn.loc.card.CardPayment.Status;
import vn.loc.ledger.AccountKind;
import vn.loc.ledger.Ledger;
import vn.loc.ledger.Posting;
import vn.loc.ledger.Reference;
import vn.loc.outbox.Outbox;
import vn.loc.outbox.Topics;
import vn.loc.shared.ApiException;
import vn.loc.shared.Crypto;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

/**
 * Answers the card network. A payment first holds the money, and the journal is written when the shop takes it. The network
 * repeats a message when it got no answer, so every message can arrive more than once.
 */
@Service
public class CardPayments {

    static final String CAPTURED = "card.captured";
    static final String REFUNDED = "card.refunded";
    private static final String PURPOSE = "CARD_PAYMENT";
    /** After this many wrong codes in a row the card is frozen, because someone may be guessing. */
    private static final int MAX_WRONG_TRIES = 5;
    /** Larger payments in a shop need the card PIN, smaller ones are only a tap. */
    private static final BigDecimal PIN_FROM = new BigDecimal("1000000");

    record Request(String networkRef, String cardNumber, String expiry, String securityCode, String cardPin, Channel channel,
            String merchantName, String categoryCode, Money money) {
    }

    record Decision(boolean approved, DeclineReason reason) {
    }

    /** What a customer really spent with one payment. */
    public record Spending(UUID paymentId, UUID userId, String merchantName, String categoryCode, boolean cash, Money net,
            OffsetDateTime at) {
    }

    private record Payload(UUID paymentId) {
    }

    private final CardStore cards;
    private final CardPaymentStore payments;
    private final CardSecrets secrets;
    private final PasswordEncoder encoder;
    private final Ledger ledger;
    private final Outbox outbox;

    CardPayments(CardStore cards, CardPaymentStore payments, CardSecrets secrets, PasswordEncoder encoder, Ledger ledger,
            Outbox outbox) {
        this.cards = cards;
        this.payments = payments;
        this.secrets = secrets;
        this.encoder = encoder;
        this.ledger = ledger;
        this.outbox = outbox;
    }

    /** The card stays locked until the end, so payments at the same moment are checked against the limit one by one. */
    @Transactional
    public Decision authorize(Request request) {
        Optional<Card> found = cards.byNumberForUpdate(secrets.hash(request.cardNumber()));
        if (found.isEmpty()) {
            return new Decision(false, DeclineReason.CARD_NOT_FOUND);
        }
        Optional<CardPayment> earlier = payments.byNetworkRef(request.networkRef());
        if (earlier.isPresent()) {
            return new Decision(earlier.get().status() != Status.DECLINED, earlier.get().declineReason());
        }
        Card card = found.get();
        UUID id = UUID.randomUUID();
        DeclineReason reason = check(card, request);
        if (reason == null && !ledger.tryHold(reference(id), card.accountId(), request.money())) {
            reason = DeclineReason.INSUFFICIENT_FUNDS;
        }
        payments.insert(new CardPayment(id, card.id(), request.networkRef(), request.channel(), request.merchantName(),
                request.categoryCode(), request.money().amount(), request.money().currency(),
                reason == null ? Status.AUTHORIZED : Status.DECLINED, reason, null, BigDecimal.ZERO, null));
        return new Decision(reason == null, reason);
    }

    /** Returns null when nothing speaks against the payment. */
    private DeclineReason check(Card card, Request request) {
        if (card.status() != Card.Status.ACTIVE) {
            return DeclineReason.CARD_NOT_ACTIVE;
        }
        if (card.expiresOn().isBefore(Vietnam.today())) {
            return DeclineReason.CARD_EXPIRED;
        }
        DeclineReason wrong = checkCodes(card, request);
        if (wrong != null) {
            countWrongTry(card);
            return wrong;
        }
        if (card.wrongTries() > 0) {
            cards.setWrongTries(card.id(), 0);
        }
        Rule rule = card.rules().get(request.channel());
        if (!rule.enabled()) {
            return DeclineReason.CHANNEL_OFF;
        }
        BigDecimal used = payments.usedSince(card.id(), request.channel(), Vietnam.startOf(Vietnam.today()));
        return used.add(request.money().amount()).compareTo(rule.dailyLimit()) > 0 ? DeclineReason.OVER_DAILY_LIMIT : null;
    }

    private DeclineReason checkCodes(Card card, Request request) {
        boolean detailsMatch = card.expiry().equals(request.expiry()) && (request.channel() != Channel.ONLINE
                || request.securityCode() != null
                && Crypto.sameText(secrets.securityCode(request.cardNumber(), card.expiry()), request.securityCode()));
        if (!detailsMatch) {
            return DeclineReason.WRONG_DETAILS;
        }
        boolean needsPin = request.channel() == Channel.ATM
                || request.channel() == Channel.STORE && request.money().amount().compareTo(PIN_FROM) >= 0;
        boolean pinMatches = card.pinHash() != null && request.cardPin() != null
                && encoder.matches(request.cardPin(), card.pinHash());
        return needsPin && !pinMatches ? DeclineReason.WRONG_PIN : null;
    }

    private void countWrongTry(Card card) {
        int tries = card.wrongTries() + 1;
        if (tries < MAX_WRONG_TRIES) {
            cards.setWrongTries(card.id(), tries);
        } else {
            cards.setStatus(card.id(), Card.Status.FROZEN);
            cards.addChange(card.id(), "FROZEN_AFTER_WRONG_TRIES", null);
        }
    }

    /** The shop takes the money, or a part of it. The rest of the hold is free again. */
    @Transactional
    public void capture(String networkRef, Money money) {
        CardPayment payment = lock(networkRef);
        if (payment.status() == Status.CAPTURED && payment.capturedAmount().compareTo(money.amount()) == 0) {
            return;
        }
        requireStatus(payment, Status.AUTHORIZED);
        if (money.amount().compareTo(payment.amount()) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID, "More than was authorized");
        }
        ledger.capture(reference(payment.id()), PURPOSE, List.of(
                Posting.debit(account(payment), money), Posting.credit(network(money), money)));
        payments.capture(payment.id(), money.amount());
        publish(CAPTURED, payment.id());
    }

    /** The shop gave up, or never took the money. */
    @Transactional
    public void release(String networkRef) {
        CardPayment payment = lock(networkRef);
        if (payment.status() == Status.RELEASED) {
            return;
        }
        requireStatus(payment, Status.AUTHORIZED);
        ledger.release(reference(payment.id()));
        payments.release(payment.id());
    }

    @Transactional
    public void refund(String networkRef, String refundRef, Money money) {
        CardPayment payment = lock(networkRef);
        requireStatus(payment, Status.CAPTURED);
        UUID refundId = UUID.randomUUID();
        // The database refuses refunds that add up to more than the payment. The check here only gives a clear answer.
        if (!payments.isRefunded(refundRef)
                && payment.refundedAmount().add(money.amount()).compareTo(payment.capturedAmount()) > 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, ApiException.AMOUNT_INVALID, "More than was paid");
        }
        if (payments.addRefund(refundId, payment.id(), refundRef, money.amount())) {
            ledger.post(new Reference(Reference.Type.CARD_REFUND, refundId), "CARD_REFUND", List.of(
                    Posting.debit(network(money), money), Posting.credit(account(payment), money)));
            publish(REFUNDED, payment.id());
        }
    }

    /** Empty when the money never left or came back in full. */
    @Transactional(readOnly = true)
    public Optional<Spending> spending(UUID paymentId) {
        return payments.find(paymentId).filter(p -> p.status() == Status.CAPTURED)
                .filter(p -> p.capturedAmount().compareTo(p.refundedAmount()) > 0)
                .map(p -> new Spending(p.id(), cards.find(p.cardId()).orElseThrow().userId(), p.merchantName(), p.categoryCode(),
                        p.channel() == Channel.ATM, new Money(p.capturedAmount().subtract(p.refundedAmount()), p.currency()),
                        p.createdAt()));
    }

    private CardPayment lock(String networkRef) {
        return payments.byNetworkRefForUpdate(networkRef).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "card_payment_not_found", "No payment has this reference"));
    }

    private static void requireStatus(CardPayment payment, Status status) {
        if (payment.status() != status) {
            throw new ApiException(HttpStatus.CONFLICT, "card_payment_closed", "The payment is " + payment.status());
        }
    }

    private UUID account(CardPayment payment) {
        return cards.find(payment.cardId()).orElseThrow().accountId();
    }

    private UUID network(Money money) {
        return ledger.systemAccount(AccountKind.CARD_PAYABLE, money.currency());
    }

    private void publish(String type, UUID paymentId) {
        outbox.append(Topics.CARDS, type, paymentId, new Payload(paymentId));
    }

    private static Reference reference(UUID paymentId) {
        return new Reference(Reference.Type.CARD_PAYMENT, paymentId);
    }
}
