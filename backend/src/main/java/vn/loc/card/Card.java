package vn.loc.card;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;

record Card(UUID id, UUID userId, UUID accountId, String numberEncrypted, String last4, String holderName, LocalDate expiresOn,
        Status status, Map<Channel, Rule> rules, String pinHash, int wrongTries, OffsetDateTime createdAt) {

    enum Status {
        ACTIVE, FROZEN, CANCELLED
    }

    record Rule(boolean enabled, BigDecimal dailyLimit) {

        /** Whether changing to the other rule lets more money leave. */
        boolean isTighterThan(Rule other) {
            return !enabled && other.enabled || dailyLimit.compareTo(other.dailyLimit) < 0;
        }
    }

    /** Printed on the card as month and year. The card works until the end of that month. */
    String expiry() {
        return expiresOn.format(DateTimeFormatter.ofPattern("MM/yy"));
    }
}
