package vn.loc.groups;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.loc.groups.Debts.Debt;

class DebtsTest {

    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID C = new UUID(0, 3);

    @Test
    void asksEachPersonToPayOnce() {
        assertThat(Debts.of(Map.of(A, vnd(640), B, vnd(-320), C, vnd(-320))))
                .containsExactlyInAnyOrder(new Debt(B, A, vnd(320)), new Debt(C, A, vnd(320)));
        assertThat(Debts.of(Map.of(A, vnd(0), B, vnd(0)))).isEmpty();
    }

    @Test
    void alwaysEndsEvenWithFewPayments() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            Map<UUID, BigDecimal> nets = new HashMap<>();
            long sum = 0;
            int members = 2 + random.nextInt(10);
            for (int i = 1; i < members; i++) {
                long net = random.nextLong(-1_000_000, 1_000_000);
                nets.put(new UUID(1, i), vnd(net));
                sum += net;
            }
            nets.put(new UUID(1, 0), vnd(-sum));

            List<Debt> debts = Debts.of(nets);

            assertThat(debts).hasSizeLessThan(members);
            debts.forEach(d -> {
                nets.merge(d.from(), d.amount(), BigDecimal::add);
                nets.merge(d.to(), d.amount().negate(), BigDecimal::add);
            });
            assertThat(nets.values()).allMatch(net -> net.signum() == 0);
        }
    }

    @Test
    void splitsWithoutLosingADong() {
        Map<UUID, BigDecimal> shares = Debts.equally(vnd(100_000), List.of(A, B, C));
        assertThat(shares).containsEntry(A, vnd(33_334)).containsEntry(B, vnd(33_333)).containsEntry(C, vnd(33_333));
    }

    private static BigDecimal vnd(long amount) {
        return BigDecimal.valueOf(amount);
    }
}
