package vn.loc.weborder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.identity.Devices;
import vn.loc.identity.PinVerifier;
import vn.loc.shared.Money;
import vn.loc.transaction.Transfers;
import vn.loc.weborder.WebOrder.Status;

@RestController
@RequestMapping("/api/v1/web-orders")
class WebOrderController {

    record TransferRequest(
            @NotNull @Pattern(regexp = "[A-Z]{2,10}") String toBank,
            @NotNull @Pattern(regexp = "\\d{6,19}") String toAccountNo,
            @NotBlank @Size(max = 100) String toName,
            @NotNull @Positive @Digits(integer = 13, fraction = 0) BigDecimal amount,
            @Size(max = 140) String note) {
    }

    record PaymentRequest(@NotBlank @Size(max = 40) String paymentId, Integer installments) {

        @AssertTrue(message = "1, 3 or 6")
        boolean isInstallmentsValid() {
            return installments == null || Set.of(1, 3, 6).contains(installments);
        }
    }

    record PinRequest(@NotNull @Pattern(regexp = "\\d{6}") String pin) {
    }

    private final WebOrders orders;
    private final PinVerifier pins;
    private final Devices devices;

    WebOrderController(WebOrders orders, PinVerifier pins, Devices devices) {
        this.orders = orders;
        this.pins = pins;
        this.devices = devices;
    }

    @PostMapping("/transfers")
    @ResponseStatus(HttpStatus.CREATED)
    WebOrder transfer(@AuthenticationPrincipal Jwt user, @Valid @RequestBody TransferRequest request) {
        return orders.transfer(id(user), devices.nameOf(user), new Transfers.Order(request.toBank(), request.toAccountNo(),
                request.toName().strip(), Money.vnd(request.amount()), request.note()));
    }

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    WebOrder payment(@AuthenticationPrincipal Jwt user, @Valid @RequestBody PaymentRequest request) {
        return orders.payment(id(user), devices.nameOf(user), request.paymentId(), request.installments());
    }

    @GetMapping
    List<WebOrder> waiting(@AuthenticationPrincipal Jwt user) {
        return orders.waiting(id(user));
    }

    @GetMapping("/{id}")
    WebOrder get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return orders.get(id(user), id);
    }

    @PostMapping("/{id}/approval")
    WebOrder approve(@AuthenticationPrincipal Jwt user, @PathVariable UUID id, @Valid @RequestBody PinRequest request) {
        pins.verify(id(user), request.pin());
        return orders.approve(id(user), id);
    }

    @PostMapping("/{id}/rejection")
    WebOrder decline(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return orders.close(id(user), id, Status.DECLINED);
    }

    /** The customer changed their mind on the website. */
    @DeleteMapping("/{id}")
    WebOrder cancel(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return orders.close(id(user), id, Status.CANCELLED);
    }

    private static UUID id(Jwt user) {
        return UUID.fromString(user.getSubject());
    }
}
