package vn.loc.paymentgateway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.paymentgateway.MerchantRole.Permission;
import vn.loc.shared.Idempotency;
import vn.loc.shared.Money;

/** Used by the shop's own server with an API key, and by its staff who name the shop in a header. */
@RestController
@RequestMapping("/api/v1")
class ShopApiController {

    record PaymentRequest(
            @NotNull @Pattern(regexp = "[A-Za-z0-9._-]{1,64}") String orderId,
            @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @NotNull @Pattern(regexp = "VND") String currency,
            @Size(max = 140) String description,
            @Size(max = 500) @Pattern(regexp = "https?://.+") String returnUrl,
            @Min(5) @Max(43_200) Integer expiresInMinutes) {
    }

    record RefundRequest(
            @NotNull String paymentId,
            @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @Size(max = 140) String reason) {
    }

    private final MerchantAccess access;
    private final PaymentRequestService requests;
    private final PaymentStore payments;
    private final RefundService refundService;
    private final RefundStore refunds;
    private final PaymentViews views;
    private final SalesReport sales;

    ShopApiController(MerchantAccess access, PaymentRequestService requests, PaymentStore payments,
            RefundService refundService, RefundStore refunds, PaymentViews views, SalesReport sales) {
        this.access = access;
        this.requests = requests;
        this.payments = payments;
        this.refundService = refundService;
        this.refunds = refunds;
        this.views = views;
        this.sales = sales;
    }

    @PostMapping("/payment-requests")
    @ResponseStatus(HttpStatus.CREATED)
    PaymentViews.ForShop create(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody PaymentRequest request) {
        Caller caller = access.require(user, merchantId, Permission.CREATE_PAYMENT);
        return requests.create(caller, key, new PaymentRequestService.Command(request.orderId(),
                new Money(request.amount(), request.currency()), request.description(), request.returnUrl(),
                request.expiresInMinutes()));
    }

    @PostMapping("/payment-requests/{id}/expiry")
    PaymentViews.ForShop close(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId, @PathVariable String id) {
        Caller caller = access.require(user, merchantId, Permission.CREATE_PAYMENT);
        return requests.close(caller, PublicId.PAYMENT.parse(id));
    }

    @GetMapping("/payment-requests/summary")
    SalesReport.Summary summary(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId) {
        return sales.lastDays(access.require(user, merchantId, Permission.VIEW).merchantId());
    }

    @GetMapping("/payment-requests/{id}")
    PaymentViews.ForShop get(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId, @PathVariable String id) {
        Caller caller = access.require(user, merchantId, Permission.VIEW);
        return views.forShop(ofShop(caller, PublicId.PAYMENT.parse(id), PublicId.PAYMENT));
    }

    @GetMapping("/payment-requests")
    List<PaymentViews.ForShop> latest(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        Caller caller = access.require(user, merchantId, Permission.VIEW);
        return payments.latest(caller.merchantId(), limit).stream().map(views::forShop).toList();
    }

    @PostMapping("/refunds")
    @ResponseStatus(HttpStatus.ACCEPTED)
    PaymentViews.RefundView refund(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId,
            @RequestHeader(Idempotency.HEADER) @Pattern(regexp = Idempotency.KEY_PATTERN) String key,
            @Valid @RequestBody RefundRequest request) {
        Caller caller = access.require(user, merchantId, Permission.REFUND);
        return refundService.create(caller, key,
                new RefundService.Command(request.paymentId(), Money.vnd(request.amount()), request.reason()));
    }

    @GetMapping("/refunds/{id}")
    PaymentViews.RefundView refund(Authentication user,
            @RequestHeader(name = MerchantAccess.MERCHANT_HEADER, required = false) UUID merchantId, @PathVariable String id) {
        Caller caller = access.require(user, merchantId, Permission.VIEW);
        Refund refund = refunds.find(PublicId.REFUND.parse(id)).orElseThrow(PublicId.REFUND::notFound);
        return PaymentViews.refund(ofShop(caller, refund.paymentId(), PublicId.REFUND), refund);
    }

    /** Another shop's payment looks exactly like one that does not exist. */
    private Payment ofShop(Caller caller, UUID paymentId, PublicId asked) {
        return payments.find(paymentId).filter(p -> p.merchantId().equals(caller.merchantId())).orElseThrow(asked::notFound);
    }
}
