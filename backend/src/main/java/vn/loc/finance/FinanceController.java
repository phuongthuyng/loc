package vn.loc.finance;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.shared.ApiException;
import vn.loc.shared.Money;

@RestController
@RequestMapping("/api/v1/finance")
class FinanceController {

    record EntryView(UUID id, Entry.Source source, UUID sourceId, Entry.Direction direction, String counterparty, Money money,
            Category category, Instant happenedAt) {

        static EntryView of(Entry e) {
            return new EntryView(e.id(), e.source(), e.sourceId(), e.direction(), e.counterparty(), e.money(), e.category(),
                    e.happenedAt());
        }
    }

    record CategoryRequest(@NotNull Category category, Boolean remember) {
    }

    record BudgetRequest(@NotNull Map<@NotNull Category,
            @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal> categories) {
    }

    private final Entries entries;
    private final Reports reports;

    FinanceController(Entries entries, Reports reports) {
        this.entries = entries;
        this.reports = reports;
    }

    /** @param month such as 2026-12 */
    @GetMapping("/months/{month}")
    Reports.Report month(@AuthenticationPrincipal Jwt user, @PathVariable YearMonth month) {
        return reports.of(id(user), known(month));
    }

    @GetMapping("/months/{month}/entries")
    List<EntryView> entries(@AuthenticationPrincipal Jwt user, @PathVariable YearMonth month,
            @RequestParam(required = false) Category category) {
        return entries.ofMonth(id(user), known(month), category).stream().map(EntryView::of).toList();
    }

    @PutMapping("/entries/{id}/category")
    EntryView category(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody CategoryRequest request) {
        return EntryView.of(entries.changeCategory(id(user), id, request.category(), Boolean.TRUE.equals(request.remember())));
    }

    @PutMapping("/budget")
    Reports.Report budget(@AuthenticationPrincipal Jwt user, @Valid @RequestBody BudgetRequest request) {
        return reports.setBudget(id(user), request.categories());
    }

    /** Java accepts years that the database cannot store. */
    private static YearMonth known(YearMonth month) {
        if (month.getYear() < 2000 || month.getYear() > 2100) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "month_out_of_range", "The year must be between 2000 and 2100");
        }
        return month;
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
