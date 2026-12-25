package vn.loc.staff;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff")
class StaffController {

    record Invitation(@NotNull @Email @Size(max = 255) String email, @NotBlank @Size(max = 100) String fullName,
            @NotNull StaffRole role, @NotBlank @Size(max = 500) String reason) {
    }

    record RoleChange(@NotNull StaffRole role, @NotBlank @Size(max = 500) String reason) {
    }

    record Reason(@NotBlank @Size(max = 500) String reason) {
    }

    record SetUp(@NotNull @Size(max = 255) String email, @NotNull @Size(max = 64) String code,
            @NotNull @Size(min = 12, max = 128) String password) {
    }

    private final StaffMembers members;
    private final StaffAccess access;

    StaffController(StaffMembers members, StaffAccess access) {
        this.members = members;
        this.access = access;
    }

    @GetMapping("/members")
    List<StaffMembers.Member> all(@AuthenticationPrincipal Staff staff) {
        access.require(staff, Permission.VIEW_STAFF);
        return members.all();
    }

    @GetMapping("/roles")
    Map<StaffRole, List<Permission>> roles(@AuthenticationPrincipal Staff staff) {
        access.require(staff, Permission.VIEW_STAFF);
        return Stream.of(StaffRole.values()).collect(Collectors.toMap(role -> role, StaffRole::permissions,
                (first, second) -> first, () -> new EnumMap<>(StaffRole.class)));
    }

    @PostMapping("/members")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval invite(@AuthenticationPrincipal Staff staff, @Valid @RequestBody Invitation invitation) {
        access.require(staff, Permission.MANAGE_STAFF);
        return members.invite(staff, invitation.email(), invitation.fullName().strip(), invitation.role(), invitation.reason());
    }

    @PostMapping("/members/{id}/role-change")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval changeRole(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody RoleChange change) {
        access.require(staff, Permission.MANAGE_STAFF);
        return members.changeRole(staff, id, change.role(), change.reason());
    }

    @PostMapping("/members/{id}/lock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void lock(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.MANAGE_STAFF);
        members.lock(staff, id, reason.reason());
    }

    @PostMapping("/auth/setup")
    StaffMembers.Authenticator setUp(@Valid @RequestBody SetUp request) {
        return members.setUp(request.email(), request.code(), request.password());
    }
}
