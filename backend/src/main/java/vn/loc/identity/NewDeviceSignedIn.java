package vn.loc.identity;

import java.util.UUID;

/** Published in the transaction of the sign-in. */
public record NewDeviceSignedIn(UUID userId, UUID signInId, String device) {
}
