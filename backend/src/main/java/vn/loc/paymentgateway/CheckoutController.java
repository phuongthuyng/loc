package vn.loc.paymentgateway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.Set;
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
import vn.loc.bank.BankOrderStatus;
import vn.loc.identity.PinVerifier;
import vn.loc.paymentgateway.PaymentAttempt.Method;
import vn.loc.paylater.PayLater;
import vn.loc.shared.ApiException;
import vn.loc.shared.Idempotency;
import vn.loc.wallet.PaySource;

/** The payer's side of an order. The payment id is random and is the link itself, so no login is needed. */
@RestController
@RequestMapping("/api/v1/payments/{id}")
class CheckoutController {

    record AttemptRequest(@NotNull Method method, @Pattern(regexp = "\\d{6}") String pin, PaySource source, UUID cardId,
            @Pattern(regexp = "[A-Z0-9]{3,20}") String voucher, Integer installments) {

        @AssertTrue(message = "1, 3 or 6 installments, without a card or voucher")
        boolean isInstallmentsValid() {
            return installments == null || Set.of(1, 3, 6).contains(installments) && cardId == null && voucher == null;
        }
    }

    private final PaymentStore payments;
    private final PaymentAttempts attempts;
    private final PaymentViews views;
    private final PinVerifier pins;
    private final PayLater payLater;

    CheckoutController(PaymentStore payments, PaymentAttempts attempts, PaymentViews views, PinVerifier pins,
            PayLater payLater) {
        this.payments = payments;
        this.attempts = attempts;
        this.views = views;
        this.pins = pins;
        this.payLater = payLater;
    }

    @GetMapping
    PaymentViews.ForPayer get(@PathVariable String id) {
        return views.forPayer(payments.find(PublicId.PAYMENT.parse(id)).orElseThrow(PublicId.PAYMENT::notFound));
    }

    @PostMapping("/attempts")
    ResponseEntity<Object> pay(@PathVariable String id, @AuthenticationPrincipal Jwt user,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody AttemptRequest request) {
        Payer payer = request.method() == Method.LOC ? verifiedPayer(user, request) : null;
        PaymentViews.Attempt attempt = attempts.start(PublicId.PAYMENT.parse(id), key, request.method(), payer);
        if (attempt.status() == BankOrderStatus.FAILED) {
            ProblemDetail problem = ApiException.problem(HttpStatus.UNPROCESSABLE_CONTENT,
                    "insufficient_funds", "There is not enough available money");
            problem.setProperty("attempt", attempt);
            return ResponseEntity.unprocessableContent().body(problem);
        }
        HttpStatus status = attempt.status().isOpen() ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(attempt);
    }

    /** What the customer has to pay back for this order. */
    @GetMapping("/pay-later")
    PayLater.PurchaseView payLater(@PathVariable String id, @AuthenticationPrincipal Jwt user) {
        return payLater.ofPayment(UUID.fromString(user.getSubject()), PublicId.PAYMENT.parse(id)).orElseThrow(PublicId.PAYMENT::notFound);
    }

    private Payer verifiedPayer(Jwt user, AttemptRequest request) {
        if (user == null || request.pin() == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "login_required", "Log in and send the PIN to pay with Lộc");
        }
        UUID userId = UUID.fromString(user.getSubject());
        pins.verify(userId, request.pin());
        PaySource source = request.cardId() != null || request.source() == null ? PaySource.ACCOUNT : request.source();
        return new Payer(userId, source, request.cardId(), request.voucher(), request.installments());
    }
}
