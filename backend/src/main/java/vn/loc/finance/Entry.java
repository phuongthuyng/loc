package vn.loc.finance;

import java.time.Instant;
import java.util.UUID;
import vn.loc.shared.Money;

/** @param category null for money that came in */
record Entry(UUID id, UUID userId, Source source, UUID sourceId, Direction direction, String counterparty, Money money,
        Category category, Instant happenedAt) {

    enum Source {
        TRANSFER, SHOP_PAYMENT, CARD_PAYMENT, WALLET_TRANSFER, SERVICE_PAYMENT, GROUP_PAYMENT
    }

    enum Direction {
        IN, OUT
    }

    static Entry in(UUID userId, Source source, UUID sourceId, String from, Money money, Instant at) {
        return new Entry(UUID.randomUUID(), userId, source, sourceId, Direction.IN, from, money, null, at);
    }

    static Entry out(UUID userId, Source source, UUID sourceId, String to, Money money, Category guess, Instant at) {
        return new Entry(UUID.randomUUID(), userId, source, sourceId, Direction.OUT, to, money, guess, at);
    }

    Entry with(Category newCategory) {
        return new Entry(id, userId, source, sourceId, direction, counterparty, money, newCategory, happenedAt);
    }
}
