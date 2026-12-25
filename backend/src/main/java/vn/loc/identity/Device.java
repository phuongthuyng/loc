package vn.loc.identity;

import java.util.UUID;

/** Told by the caller, so it helps a customer to recognise a session and proves nothing. Both parts can be missing. */
record Device(UUID id, String name) {
}
