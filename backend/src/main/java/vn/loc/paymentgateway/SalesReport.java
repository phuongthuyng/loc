package vn.loc.paymentgateway;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import vn.loc.shared.Vietnam;

/** What a shop sold in the last week, before fees and refunds. */
@Component
class SalesReport {

    private static final int DAYS = 7;

    /** @param days oldest first, the last one is today */
    record Summary(List<Day> days, List<MethodTotal> methods, int createdToday, String currency) {
    }

    record Day(LocalDate date, BigDecimal amount, int orders) {
    }

    record MethodTotal(PaymentAttempt.Method method, BigDecimal amount) {
    }

    private final JdbcClient jdbc;

    SalesReport(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Summary lastDays(UUID merchantId) {
        LocalDate today = Vietnam.today();
        LocalDate first = today.minusDays(DAYS - 1);
        Map<LocalDate, Day> sold = jdbc.sql("""
                SELECT (paid_at AT TIME ZONE :zone)::date AS date, sum(amount) AS amount, count(*) AS orders
                FROM payments WHERE merchant_id = :merchant AND paid_at >= :since GROUP BY 1""")
                .param("zone", Vietnam.ZONE.getId()).param("merchant", merchantId).param("since", Vietnam.startOf(first))
                .query(Day.class).list().stream()
                .map(day -> new Day(day.date(), plain(day.amount()), day.orders()))
                .collect(Collectors.toMap(Day::date, Function.identity()));
        List<MethodTotal> methods = jdbc.sql("""
                SELECT a.method, sum(p.amount) AS amount
                FROM payments p JOIN payment_attempts a ON a.payment_id = p.id AND a.status = 'SUCCEEDED'
                WHERE p.merchant_id = :merchant AND p.paid_at >= :since GROUP BY a.method ORDER BY 2 DESC""")
                .param("merchant", merchantId).param("since", Vietnam.startOf(first)).query(MethodTotal.class).list().stream()
                .map(total -> new MethodTotal(total.method(), plain(total.amount()))).toList();
        int createdToday = jdbc.sql("SELECT count(*) FROM payments WHERE merchant_id = :merchant AND created_at >= :since")
                .param("merchant", merchantId).param("since", Vietnam.startOf(today)).query(Integer.class).single();
        return new Summary(IntStream.range(0, DAYS).mapToObj(first::plusDays)
                .map(date -> sold.getOrDefault(date, new Day(date, BigDecimal.ZERO, 0))).toList(), methods, createdToday, "VND");
    }

    private static BigDecimal plain(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.UNNECESSARY);
    }
}
