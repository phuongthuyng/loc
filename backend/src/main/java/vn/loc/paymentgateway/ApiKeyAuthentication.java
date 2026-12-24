package vn.loc.paymentgateway;

import java.util.List;
import java.util.UUID;
import org.springframework.security.authentication.AbstractAuthenticationToken;

class ApiKeyAuthentication extends AbstractAuthenticationToken {

    private final UUID merchantId;
    private final UUID keyId;

    ApiKeyAuthentication(UUID merchantId, UUID keyId) {
        super(List.of());
        this.merchantId = merchantId;
        this.keyId = keyId;
        setAuthenticated(true);
    }

    UUID merchantId() {
        return merchantId;
    }

    UUID keyId() {
        return keyId;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return keyId;
    }
}
