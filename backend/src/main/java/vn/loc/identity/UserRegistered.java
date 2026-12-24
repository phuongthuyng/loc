package vn.loc.identity;

import java.util.UUID;

/** Published inside the registration transaction, so listeners can add their part of a new customer. */
public record UserRegistered(UUID userId, String phone) {
}
