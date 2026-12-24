package vn.loc.savings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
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
import vn.loc.identity.PinVerifier;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

@Validated
@RestController
@RequestMapping("/api/v1/savings")
class DepositController {

    private static final String LOWEST = "100000";
    private static final String HIGHEST = "10000000000";

    record OpenRequest(@NotNull @DecimalMin(LOWEST) @DecimalMax(HIGHEST) @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @NotNull Integer termMonths, @NotNull Boolean renews, @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    record RenewalRequest(@NotNull Boolean renews) {
    }

    record CloseRequest(@NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    private final Deposits deposits;
    private final PinVerifier pins;

    DepositController(Deposits deposits, PinVerifier pins) {
        this.deposits = deposits;
        this.pins = pins;
    }

    @GetMapping("/rates")
    List<DepositStore.Rate> rates() {
        return deposits.rates();
    }

    /** What the customer would get, before anything is moved. */
    @GetMapping("/quote")
    Deposits.Quote quote(@RequestParam @DecimalMin(LOWEST) @DecimalMax(HIGHEST) BigDecimal amount, @RequestParam int termMonths) {
        return deposits.quote(Money.vnd(amount), termMonths);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DepositView open(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody OpenRequest request) {
        pins.verify(id(user), request.pin());
        return deposits.open(id(user), key, Money.vnd(request.amount()), request.termMonths(), request.renews());
    }

    @GetMapping
    List<DepositView> list(@AuthenticationPrincipal Jwt user) {
        return deposits.ofUser(id(user));
    }

    @GetMapping("/{id}")
    DepositView get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return deposits.get(id(user), id);
    }

    @PutMapping("/{id}/renewal")
    DepositView renewal(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody RenewalRequest request) {
        return deposits.setRenews(id(user), id, request.renews());
    }

    @PostMapping("/{id}/closure")
    DepositView close(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody CloseRequest request) {
        pins.verify(id(user), request.pin());
        return deposits.closeNow(id(user), id);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
