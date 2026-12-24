package vn.loc.paymentgateway;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import vn.loc.shared.ApiException;

/** Ids as shops see them, such as {@code pay_…}, so a refund id cannot be mistaken for a payment id. */
enum PublicId {
    PAYMENT("pay_"), REFUND("re_"), SETTLEMENT("set_");

    private final String prefix;

    PublicId(String prefix) {
        this.prefix = prefix;
    }

    String of(UUID id) {
        return prefix + id.toString().replace("-", "");
    }

    UUID parse(String value) {
        if (!value.matches(prefix + "[0-9a-f]{32}")) {
            throw notFound();
        }
        String hex = value.substring(prefix.length());
        return new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16), Long.parseUnsignedLong(hex.substring(16), 16));
    }

    ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, name().toLowerCase() + "_not_found", "Nothing has this id");
    }
}
