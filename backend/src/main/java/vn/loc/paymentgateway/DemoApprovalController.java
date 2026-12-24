package vn.loc.paymentgateway;

import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.paymentgateway.MerchantRole.Permission;

/** Lets an owner approve their own shop, for trying the product before the admin portal exists. */
@RestController
@ConditionalOnBooleanProperty("loc.demo.enabled")
class DemoApprovalController {

    private final Merchants merchants;
    private final MerchantAccess access;

    DemoApprovalController(Merchants merchants, MerchantAccess access) {
        this.merchants = merchants;
        this.access = access;
    }

    @PostMapping("/api/v1/demo/merchants/{merchantId}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(Authentication user, @PathVariable UUID merchantId) {
        access.require(user, merchantId, Permission.MANAGE);
        merchants.approve(merchantId);
    }
}
