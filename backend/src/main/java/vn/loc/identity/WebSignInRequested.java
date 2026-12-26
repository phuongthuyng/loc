package vn.loc.identity;

import java.util.UUID;

/** A browser waits for the customer to let it in. */
public record WebSignInRequested(UUID userId, UUID requestId, String browser) {
}
