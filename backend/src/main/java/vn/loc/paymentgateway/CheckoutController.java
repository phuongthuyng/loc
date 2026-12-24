package vn.loc.paymentgateway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.PinVerifier;
import vn.loc.paymentgateway.PaymentAttempt.Method;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;

/** The payer's side of an order. The payment id is random and is the link itself, so no login is needed. */
@RestController
@RequestMapping("/api/v1/payments/{id}")
class CheckoutController {

    record AttemptRequest(@NotNull Method method, @Pattern(regexp = "\\d{6}") String pin) {
    }

    private final PaymentStore payments;
    private final PaymentAttempts attempts;
    private final PaymentViews views;
    private final PinVerifier pins;

    CheckoutController(PaymentStore payments, PaymentAttempts attempts, PaymentViews views, PinVerifier pins) {
        this.payments = payments;
        this.attempts = attempts;
        this.views = views;
        this.pins = pins;
    }

    @GetMapping
    PaymentViews.ForPayer get(@PathVariable String id) {
        return views.forPayer(payments.find(PublicId.PAYMENT.parse(id)).orElseThrow(PublicId.PAYMENT::notFound));
    }

    @PostMapping("/attempts")
    ResponseEntity<Object> pay(@PathVariable String id, @AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody AttemptRequest request) {
        UUID payerId = request.method() == Method.LOC ? verifiedPayer(user, request.pin()) : null;
        PaymentViews.Attempt attempt = attempts.start(PublicId.PAYMENT.parse(id), key, request.method(), payerId);
        if (attempt.status() == BankOrderStatus.FAILED) {
            ProblemDetail problem = ApiException.problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "insufficient_funds", "There is not enough available money");
            problem.setProperty("attempt", attempt);
            return ResponseEntity.unprocessableContent().body(problem);
        }
        HttpStatus status = attempt.status().isOpen() ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(attempt);
    }

    private UUID verifiedPayer(Jwt user, String pin) {
        if (user == null || pin == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "login_required", "Log in and send the PIN to pay with Lộc");
        }
        UUID userId = UUID.fromString(user.getSubject());
        pins.verify(userId, pin);
        return userId;
    }
}
