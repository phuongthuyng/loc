package vn.loc.kyc;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.kyc.IdentityCheck.Photo;
import vn.loc.kyc.IdentityCheck.Status;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

@RestController
@RequestMapping("/api/v1/staff")
class StaffIdentityController {

    /** The customer reads it. */
    record Reason(@NotBlank @Size(max = 500) String reason) {
    }

    record PhotoContent(String content) {
    }

    private final IdentityChecks checks;
    private final StaffAccess access;

    StaffIdentityController(IdentityChecks checks, StaffAccess access) {
        this.checks = checks;
        this.access = access;
    }

    @GetMapping("/identity-checks")
    List<IdentityChecks.Line> waiting(@AuthenticationPrincipal Staff staff, @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.REVIEW_CUSTOMERS);
        return checks.waiting(limit);
    }

    @GetMapping("/identity-checks/{id}")
    IdentityChecks.Case get(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.REVIEW_CUSTOMERS);
        return checks.caseOf(id);
    }

    @GetMapping("/identity-checks/{id}/photos/{kind}")
    PhotoContent photo(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @PathVariable Photo kind) {
        access.require(staff, Permission.REVIEW_CUSTOMERS);
        return new PhotoContent(checks.openPhoto(staff, id, kind));
    }

    @PostMapping("/identity-checks/{id}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void approve(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.REVIEW_CUSTOMERS);
        checks.decide(staff, id, Status.APPROVED, null);
    }

    @PostMapping("/identity-checks/{id}/rejection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reject(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.REVIEW_CUSTOMERS);
        checks.decide(staff, id, Status.REJECTED, reason.reason());
    }

    @PostMapping("/identity-checks/{id}/retake")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void askForNewPhotos(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.REVIEW_CUSTOMERS);
        checks.decide(staff, id, Status.RETAKE, reason.reason());
    }

    @PostMapping("/customers/{userId}/identity-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void askAgain(@AuthenticationPrincipal Staff staff, @PathVariable UUID userId, @Valid @RequestBody Reason reason) {
        access.require(staff, Permission.ASK_IDENTITY);
        checks.askAgain(staff, userId, reason.reason());
    }
}
