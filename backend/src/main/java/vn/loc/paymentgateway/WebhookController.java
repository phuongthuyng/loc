package vn.loc.paymentgateway;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.paymentgateway.MerchantRole.Permission;

@RestController
@RequestMapping("/api/v1/merchants/{merchantId}/webhook")
class WebhookController {

    record EndpointRequest(@NotNull @Size(max = 500) String url, @NotNull Boolean enabled) {
    }

    record Planned(UUID id) {
    }

    private final Webhooks webhooks;
    private final MerchantAccess access;

    WebhookController(Webhooks webhooks, MerchantAccess access) {
        this.webhooks = webhooks;
        this.access = access;
    }

    /** The first call creates the address and is the only one that shows the signing secret. */
    @PutMapping
    Webhooks.EndpointView save(Authentication user, @PathVariable UUID merchantId, @Valid @RequestBody EndpointRequest request) {
        access.require(user, merchantId, Permission.MANAGE);
        return webhooks.save(merchantId, request.url(), request.enabled());
    }

    @GetMapping
    Webhooks.EndpointView get(Authentication user, @PathVariable UUID merchantId) {
        access.require(user, merchantId, Permission.MANAGE);
        return webhooks.get(merchantId);
    }

    @PostMapping("/test")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Planned test(Authentication user, @PathVariable UUID merchantId) {
        access.require(user, merchantId, Permission.MANAGE);
        return new Planned(webhooks.planTest(merchantId));
    }

    @GetMapping("/messages")
    List<Webhooks.MessageView> messages(Authentication user, @PathVariable UUID merchantId,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        access.require(user, merchantId, Permission.MANAGE);
        return webhooks.latest(merchantId, limit);
    }

    @PostMapping("/messages/{messageId}/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void resend(Authentication user, @PathVariable UUID merchantId, @PathVariable UUID messageId) {
        access.require(user, merchantId, Permission.MANAGE);
        webhooks.resend(merchantId, messageId);
    }
}
