package vn.loc.savings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;
import vn.loc.shared.Vietnam;

@RestController
@RequestMapping("/api/v1/jars")
class JarController {

    private static final String HIGHEST = "10000000000";
    private static final int MAX_YEARS = 50;

    record PlanRequest(@NotBlank @Size(max = 50) String name,
            @NotNull @DecimalMin("10000") @DecimalMax(HIGHEST) @Digits(integer = 13, fraction = 0) BigDecimal target,
            @Future LocalDate targetDate,
            @DecimalMin("10000") @DecimalMax(HIGHEST) @Digits(integer = 13, fraction = 0) BigDecimal monthlyAmount,
            @Min(1) @Max(31) Integer monthlyDay, Boolean roundUp) {

        Jar.Plan toPlan() {
            if ((monthlyAmount == null) != (monthlyDay == null)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "monthly_payment_incomplete",
                        "A monthly payment needs an amount and a day");
            }
            if (targetDate != null && targetDate.isAfter(Vietnam.today().plusYears(MAX_YEARS))) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "target_date_too_far",
                        "The target date must be within " + MAX_YEARS + " years");
            }
            return new Jar.Plan(name.strip(), Money.vnd(target), targetDate,
                    monthlyAmount == null ? null : Money.vnd(monthlyAmount), monthlyDay, Boolean.TRUE.equals(roundUp));
        }
    }

    record AmountRequest(@NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount) {
    }

    private final Jars jars;

    JarController(Jars jars) {
        this.jars = jars;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    JarView create(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody PlanRequest request) {
        return jars.create(id(user), key, request.toPlan());
    }

    @GetMapping
    List<JarView> list(@AuthenticationPrincipal Jwt user) {
        return jars.ofUser(id(user));
    }

    @PutMapping("/{id}")
    JarView change(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody PlanRequest request) {
        return jars.change(id(user), id, request.toPlan());
    }

    @PostMapping("/{id}/deposits")
    JarView deposit(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody AmountRequest request) {
        return jars.deposit(id(user), id, key, Money.vnd(request.amount()));
    }

    @PostMapping("/{id}/withdrawals")
    JarView withdraw(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody AmountRequest request) {
        return jars.withdraw(id(user), id, key, Money.vnd(request.amount()));
    }

    @GetMapping("/{id}/moves")
    List<Jar.Move> moves(@AuthenticationPrincipal Jwt user, @PathVariable UUID id,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return jars.moves(id(user), id, limit);
    }

    @DeleteMapping("/{id}")
    JarView close(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return jars.close(id(user), id);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
