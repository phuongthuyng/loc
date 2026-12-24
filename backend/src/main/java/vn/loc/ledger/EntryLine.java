package vn.loc.ledger;

import java.time.Instant;
import java.util.UUID;
import vn.loc.shared.Money;

/** One side of a journal entry, as employees see it. */
public record EntryLine(UUID entryId, String purpose, AccountKind account, Side side, Money money, Instant createdAt) {
}
