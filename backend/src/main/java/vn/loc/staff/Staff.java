package vn.loc.staff;

import java.util.UUID;

/** The employee behind a request, with the role they have right now. */
public record Staff(UUID id, String email, String fullName, StaffRole role) {
}
