package vn.loc.kyc;

import java.util.UUID;

/**
 * Published inside the transaction that decides, and only for a customer who has an account already.
 *
 * @param fullName the name on the card when the check was approved, otherwise null
 */
public record IdentityDecided(UUID userId, UUID checkId, IdentityCheck.Status status, String fullName) {
}
