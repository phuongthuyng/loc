package vn.loc.paymentgateway;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import vn.loc.paymentgateway.MerchantRole.Permission;
import vn.loc.shared.ApiException;

/** The only place that decides whether someone may act for a shop. */
@Component
class MerchantAccess {

    /** Names the shop for a member, who may belong to several. An API key already belongs to one. */
    static final String MERCHANT_HEADER = "Loc-Merchant-Id";

    private final JdbcClient jdbc;

    MerchantAccess(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Caller require(Authentication authentication, UUID merchantId, Permission permission) {
        if (authentication instanceof ApiKeyAuthentication apiKey) {
            if (permission == Permission.MANAGE) {
                throw forbidden();
            }
            return new Caller(apiKey.merchantId(), null, apiKey.keyId());
        }
        if (merchantId == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "merchant_required", "Send the header " + MERCHANT_HEADER);
        }
        UUID userId = UUID.fromString(authentication.getName());
        MerchantRole role = jdbc.sql("SELECT role FROM merchant_members WHERE merchant_id = :merchant AND user_id = :user")
                .param("merchant", merchantId).param("user", userId).query(MerchantRole.class).optional()
                // Same answer for a shop that does not exist, so ids cannot be probed.
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "merchant_not_found", "No shop has this id"));
        if (!role.may(permission)) {
            throw forbidden();
        }
        return new Caller(merchantId, userId, null);
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "not_allowed", "This role or key may not do this");
    }
}
