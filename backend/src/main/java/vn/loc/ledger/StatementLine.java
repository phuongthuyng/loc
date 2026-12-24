package vn.loc.ledger;

import java.time.Instant;
import java.util.UUID;
import vn.loc.shared.Money;

public record StatementLine(
        long id, UUID entryId, Reference.Type referenceType, UUID referenceId, Side side, Money money, Instant createdAt) {
}
