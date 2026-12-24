package vn.loc.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.loc.transaction.TransactionStatus.*;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TransactionStatusTest {

    private static final Map<TransactionStatus, Set<TransactionStatus>> ALLOWED = Map.of(
            CREATED, Set.of(PROCESSING, FAILED),
            PROCESSING, Set.of(PENDING, SUCCEEDED, FAILED, UNKNOWN),
            PENDING, Set.of(SUCCEEDED, FAILED, UNKNOWN),
            UNKNOWN, Set.of(SUCCEEDED, FAILED),
            SUCCEEDED, Set.of(REVERSED),
            FAILED, Set.of(),
            REVERSED, Set.of());

    @ParameterizedTest
    @EnumSource
    void onlyListedMovesAreAllowed(TransactionStatus from) {
        for (TransactionStatus to : TransactionStatus.values()) {
            assertThat(from.canMoveTo(to)).as("%s to %s", from, to).isEqualTo(ALLOWED.get(from).contains(to));
        }
    }
}
