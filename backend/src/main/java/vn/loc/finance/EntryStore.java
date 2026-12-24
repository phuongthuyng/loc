package vn.loc.finance;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import vn.loc.shared.Money;
import vn.loc.shared.Names;
import vn.loc.shared.Vietnam;

@Repository
class EntryStore {

    private static final String IN_MONTH = " happened_at >= :from AND happened_at < :to ";

    private final JdbcClient jdbc;

    EntryStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Events of one payment can come from two topics at once. Each must see what the other one has written. */
    void lockSource(UUID sourceId) {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))").param("key", "finance." + sourceId)
                .query((rs, n) -> true).single();
    }

    /** Returns true for a new entry. A known one only gets the new amount and keeps the category the customer chose. */
    boolean save(Entry e) {
        int updated = jdbc.sql("""
                UPDATE money_entries SET amount = :amount WHERE source_type = :type AND source_id = :source AND user_id = :user""")
                .param("amount", e.money().amount()).param("type", e.source().name()).param("source", e.sourceId())
                .param("user", e.userId()).update();
        if (updated == 1) {
            return false;
        }
        jdbc.sql("""
                INSERT INTO money_entries (id, user_id, source_type, source_id, direction, counterparty, amount, currency, category,
                    happened_at)
                VALUES (:id, :user, :type, :source, :direction, :counterparty, :amount, :currency, :category, :at)""")
                .param("id", e.id()).param("user", e.userId()).param("type", e.source().name()).param("source", e.sourceId())
                .param("direction", e.direction().name()).param("counterparty", e.counterparty())
                .param("amount", e.money().amount()).param("currency", e.money().currency())
                .param("category", e.category() == null ? null : e.category().name())
                .param("at", e.happenedAt().atOffset(ZoneOffset.UTC)).update();
        return true;
    }

    void delete(Entry.Source source, UUID sourceId) {
        jdbc.sql("DELETE FROM money_entries WHERE source_type = :type AND source_id = :source")
                .param("type", source.name()).param("source", sourceId).update();
    }

    Optional<Entry> find(UUID id) {
        return jdbc.sql("SELECT * FROM money_entries WHERE id = :id").param("id", id).query(EntryStore::map).optional();
    }

    List<Entry> ofMonth(UUID userId, YearMonth month, Category category) {
        return month(jdbc.sql("SELECT * FROM money_entries WHERE user_id = :user AND" + IN_MONTH
                + "AND (:category::varchar IS NULL OR category = :category) ORDER BY happened_at DESC LIMIT 500"), userId, month)
                .param("category", category == null ? null : category.name()).query(EntryStore::map).list();
    }

    void setCategory(UUID id, Category category) {
        jdbc.sql("UPDATE money_entries SET category = :category WHERE id = :id")
                .param("category", category.name()).param("id", id).update();
    }

    void remember(UUID userId, String counterparty, Category category) {
        jdbc.sql("""
                INSERT INTO category_rules (user_id, counterparty, category) VALUES (:user, :name, :category)
                ON CONFLICT (user_id, counterparty) DO UPDATE SET category = excluded.category""")
                .param("user", userId).param("name", Names.plain(counterparty)).param("category", category.name()).update();
    }

    Optional<Category> remembered(UUID userId, String counterparty) {
        return jdbc.sql("SELECT category FROM category_rules WHERE user_id = :user AND counterparty = :name")
                .param("user", userId).param("name", Names.plain(counterparty)).query(Category.class).optional();
    }

    BigDecimal income(UUID userId, YearMonth month) {
        return month(jdbc.sql("SELECT coalesce(sum(amount), 0) FROM money_entries WHERE user_id = :user AND direction = 'IN' AND"
                + IN_MONTH), userId, month).query(BigDecimal.class).single();
    }

    Map<Category, BigDecimal> byCategory(UUID userId, YearMonth month) {
        Map<Category, BigDecimal> sums = new EnumMap<>(Category.class);
        month(jdbc.sql("SELECT category, sum(amount) AS total FROM money_entries WHERE user_id = :user AND direction = 'OUT' AND"
                + IN_MONTH + "GROUP BY category"), userId, month)
                .query(rs -> {
                    sums.put(Category.valueOf(rs.getString("category")), rs.getBigDecimal("total"));
                });
        return sums;
    }

    /** The plan of the month, or the last one before it. */
    Map<Category, BigDecimal> budget(UUID userId, YearMonth month) {
        Map<Category, BigDecimal> lines = new EnumMap<>(Category.class);
        jdbc.sql("""
                SELECT category, amount FROM budget_lines
                WHERE plan_id = (SELECT id FROM budget_plans WHERE user_id = :user AND month <= :month ORDER BY month DESC LIMIT 1)""")
                .param("user", userId).param("month", month.atDay(1))
                .query(rs -> {
                    lines.put(Category.valueOf(rs.getString("category")), rs.getBigDecimal("amount"));
                });
        return lines;
    }

    void saveBudget(UUID userId, YearMonth month, Map<Category, BigDecimal> lines) {
        UUID plan = jdbc.sql("""
                INSERT INTO budget_plans (id, user_id, month) VALUES (:id, :user, :month)
                ON CONFLICT (user_id, month) DO UPDATE SET month = excluded.month RETURNING id""")
                .param("id", UUID.randomUUID()).param("user", userId).param("month", month.atDay(1)).query(UUID.class).single();
        jdbc.sql("DELETE FROM budget_lines WHERE plan_id = :plan").param("plan", plan).update();
        lines.forEach((category, amount) ->
                jdbc.sql("INSERT INTO budget_lines (plan_id, category, amount) VALUES (:plan, :category, :amount)")
                        .param("plan", plan).param("category", category.name()).param("amount", amount).update());
    }

    private static JdbcClient.StatementSpec month(JdbcClient.StatementSpec query, UUID userId, YearMonth month) {
        return query.param("user", userId).param("from", Vietnam.startOf(month.atDay(1)))
                .param("to", Vietnam.startOf(month.plusMonths(1).atDay(1)));
    }

    private static Entry map(ResultSet rs, int row) throws SQLException {
        String category = rs.getString("category");
        return new Entry(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                Entry.Source.valueOf(rs.getString("source_type")), rs.getObject("source_id", UUID.class),
                Entry.Direction.valueOf(rs.getString("direction")), rs.getString("counterparty"),
                new Money(rs.getBigDecimal("amount"), rs.getString("currency")),
                category == null ? null : Category.valueOf(category),
                rs.getObject("happened_at", OffsetDateTime.class).toInstant());
    }
}
