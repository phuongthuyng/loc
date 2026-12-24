package vn.loc.finance;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

/** How a month went, compared with the budget of the customer. */
@Service
class Reports {

    private static final int MONTHS_SHOWN = 6;
    /** From this share of a budget on, the customer is warned. */
    private static final BigDecimal NEAR = new BigDecimal("0.9");

    enum State {
        NO_BUDGET, OK, NEAR, OVER
    }

    record Line(Category category, Money spent, Money budget, State state) {
    }

    record MonthTotal(YearMonth month, Money spent) {
    }

    /** @param left can be below zero; null without a budget */
    record Report(YearMonth month, Money income, Money spent, Money budget, Money left, List<Line> categories, Money transfers,
            Money cash, List<MonthTotal> history) {
    }

    private final EntryStore entries;

    Reports(EntryStore entries) {
        this.entries = entries;
    }

    @Transactional(readOnly = true)
    public Report of(UUID userId, YearMonth month) {
        Map<Category, BigDecimal> sums = entries.byCategory(userId, month);
        Map<Category, BigDecimal> budget = entries.budget(userId, month);
        List<Line> lines = Category.SPENDING.stream().filter(c -> sums.containsKey(c) || budget.containsKey(c))
                .map(c -> line(c, sums.getOrDefault(c, BigDecimal.ZERO), budget.get(c)))
                .sorted(Comparator.comparing((Line l) -> l.spent().amount()).reversed()).toList();
        Money spent = spent(sums);
        Money total = budget.isEmpty() ? null : Money.vnd(budget.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        List<MonthTotal> history = IntStream.range(0, MONTHS_SHOWN).mapToObj(i -> month.minusMonths(MONTHS_SHOWN - 1L - i))
                .map(m -> new MonthTotal(m, spent(entries.byCategory(userId, m)))).toList();
        return new Report(month, Money.vnd(entries.income(userId, month)), spent, total, total == null ? null : total.minus(spent),
                lines, sum(sums, Category.TRANSFER), sum(sums, Category.CASH), history);
    }

    /** From this month on. Categories that are not mentioned have no budget any more. */
    @Transactional
    public Report setBudget(UUID userId, Map<Category, BigDecimal> lines) {
        if (!Category.SPENDING.containsAll(lines.keySet())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "category_has_no_budget", "Transfers and cash are not spending");
        }
        YearMonth month = YearMonth.now(Vietnam.ZONE);
        entries.saveBudget(userId, month, lines);
        return of(userId, month);
    }

    private static Line line(Category category, BigDecimal spent, BigDecimal budget) {
        return new Line(category, Money.vnd(spent), budget == null ? null : Money.vnd(budget), state(spent, budget));
    }

    private static State state(BigDecimal spent, BigDecimal budget) {
        if (budget == null) {
            return State.NO_BUDGET;
        }
        if (spent.compareTo(budget) > 0) {
            return State.OVER;
        }
        return spent.compareTo(budget.multiply(NEAR)) >= 0 ? State.NEAR : State.OK;
    }

    private static Money spent(Map<Category, BigDecimal> sums) {
        return Money.vnd(Category.SPENDING.stream().map(c -> sums.getOrDefault(c, BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static Money sum(Map<Category, BigDecimal> sums, Category category) {
        return Money.vnd(sums.getOrDefault(category, BigDecimal.ZERO));
    }
}
