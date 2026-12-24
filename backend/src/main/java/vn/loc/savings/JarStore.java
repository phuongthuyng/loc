package vn.loc.savings;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Money;

@Repository
class JarStore {

    private final JdbcClient jdbc;

    JarStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Taken before any change of a customer's list of jars, and before the lock of a single jar. */
    void lockOwner(UUID userId) {
        jdbc.sql("SELECT id FROM users WHERE id = :user FOR NO KEY UPDATE").param("user", userId).query(UUID.class).single();
    }

    void insert(UUID id, UUID userId, Jar.Plan plan, LocalDate nextDepositOn) {
        jdbc.sql("""
                INSERT INTO jars (id, user_id, name, target, target_date, currency, monthly_amount, monthly_day, next_deposit_on,
                    round_up, status)
                VALUES (:id, :user, :name, :target, :targetDate, :currency, :monthly, :day, :next, :roundUp, 'OPEN')""")
                .param("id", id).param("user", userId).param("currency", plan.target().currency())
                .params(planParams(plan, nextDepositOn)).update();
    }

    void change(UUID id, Jar.Plan plan, LocalDate nextDepositOn) {
        jdbc.sql("""
                UPDATE jars SET name = :name, target = :target, target_date = :targetDate, monthly_amount = :monthly,
                    monthly_day = :day, next_deposit_on = :next, missed_tries = 0, round_up = :roundUp WHERE id = :id""")
                .param("id", id).params(planParams(plan, nextDepositOn)).update();
    }

    /** Only one jar collects the loose change. */
    void stopRoundUps(UUID userId) {
        jdbc.sql("UPDATE jars SET round_up = false WHERE user_id = :user AND round_up").param("user", userId).update();
    }

    List<Jar> openOfUser(UUID userId) {
        return jdbc.sql("SELECT * FROM jars WHERE user_id = :user AND status = 'OPEN' ORDER BY created_at").param("user", userId)
                .query(Jar.class).list();
    }

    Optional<Jar> find(UUID id) {
        return jdbc.sql("SELECT * FROM jars WHERE id = :id").param("id", id).query(Jar.class).optional();
    }

    Optional<Jar> findForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM jars WHERE id = :id FOR UPDATE").param("id", id).query(Jar.class).optional();
    }

    Optional<Jar> roundUpJarForUpdate(UUID userId) {
        return jdbc.sql("SELECT * FROM jars WHERE user_id = :user AND round_up AND status = 'OPEN' FOR UPDATE")
                .param("user", userId).query(Jar.class).optional();
    }

    List<UUID> due(LocalDate day) {
        return jdbc.sql("SELECT id FROM jars WHERE status = 'OPEN' AND next_deposit_on <= :day ORDER BY next_deposit_on LIMIT 500")
                .param("day", day).query(UUID.class).list();
    }

    void addMove(UUID id, UUID jarId, Jar.MoveKind kind, Money money) {
        jdbc.sql("INSERT INTO jar_moves (id, jar_id, kind, amount, currency) VALUES (:id, :jar, :kind, :amount, :currency)")
                .param("id", id).param("jar", jarId).param("kind", kind.name()).param("amount", money.amount())
                .param("currency", money.currency()).update();
        BigDecimal change = kind == Jar.MoveKind.WITHDRAWAL ? money.amount().negate() : money.amount();
        jdbc.sql("UPDATE jars SET balance = balance + :change WHERE id = :id").param("change", change).param("id", jarId).update();
    }

    boolean hasMove(UUID id) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM jar_moves WHERE id = :id)").param("id", id).query(Boolean.class).single();
    }

    List<Jar.Move> moves(UUID jarId, int limit) {
        return jdbc.sql("SELECT * FROM jar_moves WHERE jar_id = :jar ORDER BY created_at DESC LIMIT :limit")
                .param("jar", jarId).param("limit", limit)
                .query((rs, n) -> new Jar.Move(rs.getObject("id", UUID.class), Jar.MoveKind.valueOf(rs.getString("kind")),
                        new Money(rs.getBigDecimal("amount"), rs.getString("currency")),
                        rs.getObject("created_at", OffsetDateTime.class)))
                .list();
    }

    void schedule(UUID id, LocalDate nextDepositOn, int missedTries) {
        jdbc.sql("UPDATE jars SET next_deposit_on = :next, missed_tries = :tries WHERE id = :id")
                .param("next", nextDepositOn).param("tries", missedTries).param("id", id).update();
    }

    void close(UUID id) {
        jdbc.sql("UPDATE jars SET status = 'CLOSED', next_deposit_on = NULL WHERE id = :id").param("id", id).update();
    }

    private static Map<String, Object> planParams(Jar.Plan plan, LocalDate nextDepositOn) {
        Map<String, Object> params = new HashMap<>();
        params.put("name", plan.name());
        params.put("target", plan.target().amount());
        params.put("targetDate", plan.targetDate());
        params.put("monthly", plan.monthlyAmount() == null ? null : plan.monthlyAmount().amount());
        params.put("day", plan.monthlyDay());
        params.put("next", nextDepositOn);
        params.put("roundUp", plan.roundUp());
        return params;
    }
}
