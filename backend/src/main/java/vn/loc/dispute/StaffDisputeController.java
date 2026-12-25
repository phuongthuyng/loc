package vn.loc.dispute;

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
import vn.loc.staff.Approval;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

@RestController
@RequestMapping("/api/v1/staff/disputes")
class StaffDisputeController {

    /** The customer reads it, except for the reason of a proposal. */
    record Text(@NotBlank @Size(max = 500) String text) {
    }

    private final Disputes disputes;
    private final StaffAccess access;

    StaffDisputeController(Disputes disputes, StaffAccess access) {
        this.disputes = disputes;
        this.access = access;
    }

    @GetMapping
    List<Dispute.Case> list(@AuthenticationPrincipal Staff staff, @RequestParam(defaultValue = "false") boolean closed,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return disputes.cases(closed, limit);
    }

    @GetMapping("/{id}")
    Disputes.CaseDetail get(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return disputes.caseOf(id);
    }

    @PostMapping("/{id}/assignment")
    Disputes.Detail take(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return disputes.take(staff, id);
    }

    @PostMapping("/{id}/evidence-request")
    Disputes.Detail askForEvidence(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Text text) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return disputes.askForEvidence(staff, id, text.text());
    }

    @PostMapping("/{id}/rejection")
    Disputes.Detail reject(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Text text) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return disputes.reject(staff, id, text.text());
    }

    @PostMapping("/{id}/reversal")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval proposeReversal(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Text text) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return disputes.proposeReversal(staff, id, text.text());
    }
}
