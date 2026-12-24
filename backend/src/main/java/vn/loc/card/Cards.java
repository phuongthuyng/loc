package vn.loc.card;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.card.Card.Rule;
import vn.loc.corebanking.BankAccounts;
import vn.loc.corebanking.BankAccounts.BankAccount;
import vn.loc.identity.PinVerifier;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Names;
import vn.loc.shared.Vietnam;

/** What a customer can do with their cards. Raising a limit needs the PIN, lowering it does not. */
@Service
class Cards {

    static final int MAX_OPEN = 5;
    private static final int YEARS_VALID = 4;
    private static final Map<Channel, Rule> FIRST_RULES = Map.of(
            Channel.ONLINE, new Rule(true, new BigDecimal("10000000")),
            Channel.STORE, new Rule(true, new BigDecimal("20000000")),
            Channel.ATM, new Rule(true, new BigDecimal("5000000")));

    record Secrets(String number, String expiry, String securityCode, String holderName) {
    }

    private final CardStore cards;
    private final CardSecrets secrets;
    private final BankAccounts accounts;
    private final PinVerifier pins;
    private final PasswordEncoder encoder;
    private final Idempotency idempotency;
    private final TransactionTemplate transaction;

    Cards(CardStore cards, CardSecrets secrets, BankAccounts accounts, PinVerifier pins, PasswordEncoder encoder,
            Idempotency idempotency, TransactionTemplate transaction) {
        this.cards = cards;
        this.secrets = secrets;
        this.accounts = accounts;
        this.pins = pins;
        this.encoder = encoder;
        this.idempotency = idempotency;
        this.transaction = transaction;
    }

    @Transactional
    public CardView open(UUID userId, String key) {
        return idempotency.run(userId, "POST /cards", key, "", CardView.class, () -> {
            if (cards.countOpenLocked(userId) >= MAX_OPEN) {
                throw new ApiException(HttpStatus.CONFLICT, "too_many_cards", "A customer can have " + MAX_OPEN + " cards");
            }
            return CardView.of(create(userId, FIRST_RULES));
        });
    }

    List<CardView> ofUser(UUID userId) {
        return cards.ofUser(userId).stream().map(CardView::of).toList();
    }

    Card get(UUID userId, UUID id) {
        return own(userId, cards.find(id));
    }

    @Transactional
    public Secrets reveal(UUID userId, UUID id) {
        Card card = usable(userId, id);
        String number = secrets.decrypt(card);
        cards.addChange(id, "NUMBER_SHOWN", null);
        return new Secrets(number, card.expiry(), secrets.securityCode(number, card.expiry()), card.holderName());
    }

    @Transactional
    public CardView freeze(UUID userId, UUID id) {
        return changeStatus(usable(userId, id), Card.Status.FROZEN, "FROZEN");
    }

    @Transactional
    public CardView unfreeze(UUID userId, UUID id) {
        return changeStatus(usable(userId, id), Card.Status.ACTIVE, "UNFROZEN");
    }

    /** For a lost card. The old number never works again and the new card keeps the rules of the old one. */
    @Transactional
    public CardView replace(UUID userId, UUID id) {
        Card old = usable(userId, id);
        changeStatus(old, Card.Status.CANCELLED, "REPORTED_LOST");
        return CardView.of(create(userId, old.rules()));
    }

    @Transactional
    public CardView cancel(UUID userId, UUID id) {
        return changeStatus(usable(userId, id), Card.Status.CANCELLED, "CANCELLED");
    }

    /** @param pin only needed when one of the rules becomes looser */
    CardView changeRules(UUID userId, UUID id, Map<Channel, Rule> rules, String pin) {
        if (isLooser(usableNow(userId, id), rules)) {
            requirePin(userId, pin);
            return transaction.execute(status -> saveRules(usable(userId, id), rules));
        }
        return transaction.execute(status -> {
            Card card = usable(userId, id);
            // Another request may have tightened the rules after the first look.
            if (isLooser(card, rules)) {
                throw pinNeeded();
            }
            return saveRules(card, rules);
        });
    }

    CardView setPin(UUID userId, UUID id, String pin, String cardPin) {
        pins.verify(userId, pin);
        String hash = encoder.encode(cardPin);
        return transaction.execute(status -> {
            Card card = usable(userId, id);
            cards.setPin(id, hash);
            cards.addChange(id, "PIN_CHANGED", null);
            return CardView.of(cards.find(card.id()).orElseThrow());
        });
    }

    List<CardStore.Change> changes(UUID userId, UUID id) {
        return cards.changes(get(userId, id).id());
    }

    private Card create(UUID userId, Map<Channel, Rule> rules) {
        BankAccount account = accounts.ofUser(userId);
        String number = secrets.newNumber();
        var card = new Card(UUID.randomUUID(), userId, account.id(), secrets.encrypt(number), number.substring(12),
                Names.plain(account.ownerName()), YearMonth.now(Vietnam.ZONE).plusYears(YEARS_VALID).atEndOfMonth(),
                Card.Status.ACTIVE, rules, null, 0, OffsetDateTime.now());
        cards.insert(card, secrets.hash(number));
        cards.addChange(card.id(), "OPENED", null);
        return card;
    }

    private CardView changeStatus(Card card, Card.Status status, String action) {
        if (card.status() != status) {
            cards.setStatus(card.id(), status);
            cards.addChange(card.id(), action, null);
        }
        return CardView.of(cards.find(card.id()).orElseThrow());
    }

    private CardView saveRules(Card card, Map<Channel, Rule> rules) {
        rules.forEach((channel, rule) -> {
            Rule before = card.rules().get(channel);
            if (before.isTighterThan(rule) || rule.isTighterThan(before)) {
                cards.addChange(card.id(), "RULE_CHANGED", "%s: %s -> %s".formatted(channel, describe(before), describe(rule)));
            }
        });
        cards.setRules(card.id(), rules);
        return CardView.of(cards.find(card.id()).orElseThrow());
    }

    private static String describe(Rule rule) {
        return rule.enabled() ? rule.dailyLimit().setScale(0, RoundingMode.DOWN).toPlainString() : "off";
    }

    private static boolean isLooser(Card card, Map<Channel, Rule> rules) {
        return rules.entrySet().stream().anyMatch(e -> card.rules().get(e.getKey()).isTighterThan(e.getValue()));
    }

    private void requirePin(UUID userId, String pin) {
        if (pin == null) {
            throw pinNeeded();
        }
        pins.verify(userId, pin);
    }

    private static ApiException pinNeeded() {
        return new ApiException(HttpStatus.FORBIDDEN, "pin_required", "A higher limit needs the PIN");
    }

    private Card usableNow(UUID userId, UUID id) {
        return requireOpen(get(userId, id));
    }

    private Card usable(UUID userId, UUID id) {
        return requireOpen(own(userId, cards.findForUpdate(id)));
    }

    private static Card requireOpen(Card card) {
        if (card.status() == Card.Status.CANCELLED) {
            throw new ApiException(HttpStatus.CONFLICT, "card_cancelled", "This card was cancelled for good");
        }
        return card;
    }

    private static Card own(UUID userId, Optional<Card> card) {
        return card.filter(c -> c.userId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "card_not_found", "No card has this id"));
    }
}
