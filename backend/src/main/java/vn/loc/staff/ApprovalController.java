package vn.loc.staff;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/approvals")
class ApprovalController {

    record Note(@Size(max = 500) String note) {
    }

    record Refusal(@NotBlank @Size(max = 500) String note) {
    }

    private final Approvals approvals;
    private final StaffAccess access;

    ApprovalController(Approvals approvals, StaffAccess access) {
        this.approvals = approvals;
        this.access = access;
    }

    /** People without the right to approve see only their own requests. */
    @GetMapping
    List<Approval> latest(@AuthenticationPrincipal Staff staff,
            @RequestParam(defaultValue = "PENDING") Approval.Status status,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        return approvals.latest(status, limit).stream()
                .filter(a -> staff.role().may(Permission.APPROVE) || a.requestedBy().equals(staff.id())).toList();
    }

    @PostMapping("/{id}/approval")
    Approvals.Decision approve(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Note note) {
        access.require(staff, Permission.APPROVE);
        return approvals.approve(staff, id, note.note());
    }

    @PostMapping("/{id}/rejection")
    Approvals.Decision reject(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Refusal refusal) {
        access.require(staff, Permission.APPROVE);
        return approvals.reject(staff, id, refusal.note());
    }

    @PostMapping("/{id}/withdrawal")
    Approvals.Decision withdraw(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        return approvals.withdraw(staff, id);
    }
}
