package vn.loc.paymentgateway;

import java.util.UUID;

/** Who acts for a shop: one of its members, or one of its API keys. Exactly one of the two ids is set. */
record Caller(UUID merchantId, UUID userId, UUID apiKeyId) {
}
