package vn.loc.bank;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * One line of the bank's daily statement.
 *
 * @param reference our own code, as we sent it with the order
 */
public record StatementLine(String providerRef, String reference, Direction direction, BigDecimal amount, String currency,
        OffsetDateTime bookedAt) {

    public enum Direction {
        IN, OUT
    }
}
