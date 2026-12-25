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

/** Lets an owner open their own shop, because nobody reviews applications while the product is being tried. */
@RestController
@ConditionalOnBooleanProperty("loc.demo.enabled")
class DemoApprovalController {

    private final MerchantReviews reviews;
    private final MerchantAccess access;

    DemoApprovalController(MerchantReviews reviews, MerchantAccess access) {
        this.reviews = reviews;
        this.access = access;
    }

    @PostMapping("/api/v1/demo/merchants/{merchantId}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(Authentication user, @PathVariable UUID merchantId) {
        access.require(user, merchantId, Permission.MANAGE);
        reviews.approveDemo(merchantId);
    }
}
