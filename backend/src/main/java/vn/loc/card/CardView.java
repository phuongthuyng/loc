package vn.loc.card;

import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import vn.loc.shared.Money;

record CardView(UUID id, String last4, String holderName, String expiry, Card.Status status, Map<Channel, RuleView> rules,
        boolean hasPin, OffsetDateTime createdAt) {

    record RuleView(boolean enabled, Money dailyLimit) {
    }

    static CardView of(Card card) {
        Map<Channel, RuleView> rules = new EnumMap<>(Channel.class);
        card.rules().forEach((channel, rule) -> rules.put(channel, new RuleView(rule.enabled(), Money.vnd(rule.dailyLimit()))));
        return new CardView(card.id(), card.last4(), card.holderName(), card.expiry(), card.status(), rules,
                card.pinHash() != null, card.createdAt());
    }
}
