package vn.loc.groups;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;

/** Works out who should pay whom so that a group is even again after few payments. */
final class Debts {

    record Debt(UUID from, UUID to, BigDecimal amount) {
    }

    private record Side(UUID member, BigDecimal amount) {
    }

    private Debts() {
    }

    /**
     * @param nets what each member should get back, negative for members who owe. They add up to zero.
     * @return at most one payment less than there are members with an open amount
     */
    static List<Debt> of(Map<UUID, BigDecimal> nets) {
        // The id breaks ties, so that the same nets always give the same payments.
        Comparator<Side> largestFirst = Comparator.comparing(Side::amount).reversed().thenComparing(Side::member);
        PriorityQueue<Side> getting = new PriorityQueue<>(largestFirst);
        PriorityQueue<Side> owing = new PriorityQueue<>(largestFirst);
        nets.forEach((member, net) -> {
            if (net.signum() != 0) {
                (net.signum() > 0 ? getting : owing).add(new Side(member, net.abs()));
            }
        });
        List<Debt> debts = new ArrayList<>();
        while (!getting.isEmpty() && !owing.isEmpty()) {
            Side to = getting.poll();
            Side from = owing.poll();
            BigDecimal amount = to.amount().min(from.amount());
            debts.add(new Debt(from.member(), to.member(), amount));
            putBack(getting, to, amount);
            putBack(owing, from, amount);
        }
        return debts;
    }

    private static void putBack(PriorityQueue<Side> sides, Side side, BigDecimal paid) {
        BigDecimal rest = side.amount().subtract(paid);
        if (rest.signum() > 0) {
            sides.add(new Side(side.member(), rest));
        }
    }

    /** Splits an amount without losing a đồng: the first members pay one more when it does not divide evenly. */
    static Map<UUID, BigDecimal> equally(BigDecimal amount, List<UUID> members) {
        BigDecimal[] parts = amount.divideAndRemainder(BigDecimal.valueOf(members.size()));
        Map<UUID, BigDecimal> shares = new HashMap<>();
        for (int i = 0; i < members.size(); i++) {
            shares.put(members.get(i), i < parts[1].intValue() ? parts[0].add(BigDecimal.ONE) : parts[0]);
        }
        return shares;
    }
}
