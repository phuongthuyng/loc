package vn.loc.paylater;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PinVerifier;
import vn.loc.paylater.PayLater.Application;
import vn.loc.paylater.PayLater.Changes;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

@RestController
@RequestMapping("/api/v1/pay-later")
class PayLaterController {

    /** @param consent the bureau may only be asked with the agreement of the customer */
    record ApplicationRequest(
            @NotBlank @Size(max = 60) String job,
            @NotNull @PositiveOrZero @DecimalMax("1000000000") @Digits(integer = 13, fraction = 0) BigDecimal income,
            @NotNull @PositiveOrZero @DecimalMax("1000000000") @Digits(integer = 13, fraction = 0) BigDecimal otherPayments,
            @AssertTrue boolean consent) {
    }

    record ChangeRequest(@PositiveOrZero @Digits(integer = 13, fraction = 0) BigDecimal limit, Boolean autopay, Boolean reminds,
            Boolean remindReview) {
    }

    record PaymentRequest(
            @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    private final PayLater payLater;
    private final PinVerifier pins;

    PayLaterController(PayLater payLater, PinVerifier pins) {
        this.payLater = payLater;
        this.pins = pins;
    }

    @GetMapping
    PayLater.View get(@AuthenticationPrincipal Jwt user) {
        return payLater.of(id(user));
    }

    @PostMapping("/applications")
    PayLater.View apply(@AuthenticationPrincipal Jwt user, @Valid @RequestBody ApplicationRequest request) {
        return payLater.apply(id(user), new Application(request.job().strip(), Money.vnd(request.income()), Money.vnd(request.otherPayments())));
    }

    @PostMapping("/activation")
    PayLater.View activate(@AuthenticationPrincipal Jwt user) {
        payLater.activate(id(user));
        return get(user);
    }

    @PatchMapping
    PayLater.View change(@AuthenticationPrincipal Jwt user, @Valid @RequestBody ChangeRequest request) {
        payLater.change(id(user), new Changes(request.limit() == null ? null : Money.vnd(request.limit()), request.autopay(),
                request.reminds(), request.remindReview()));
        return get(user);
    }

    @DeleteMapping
    PayLater.View close(@AuthenticationPrincipal Jwt user) {
        payLater.close(id(user));
        return get(user);
    }

    @GetMapping("/plans")
    List<Plan> plans(@AuthenticationPrincipal Jwt user, @RequestParam @Positive @DecimalMax("1000000000") BigDecimal amount) {
        return payLater.plans(id(user), Money.vnd(amount));
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    PayLater.PaymentView pay(@AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody PaymentRequest request) {
        pins.verify(id(user), request.pin());
        return payLater.pay(id(user), key, Money.vnd(request.amount()));
    }

    @GetMapping("/payments/{id}")
    PayLater.PaymentView payment(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return payLater.payment(id(user), id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "payment_not_found", "No payment has this id"));
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
