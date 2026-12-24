package vn.loc.reconciliation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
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
import org.springframework.web.client.RestClientException;
import vn.loc.bank.BankReply;
import vn.loc.reconciliation.Item.Resolution;
import vn.loc.shared.ApiException;
import vn.loc.staff.Approval;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

@RestController
@RequestMapping("/api/v1/staff")
class ReconciliationController {

    record RunRequest(@NotNull LocalDate date) {
    }

    record Proposal(@NotNull Resolution resolution, @NotBlank @Size(max = 500) String reason) {
    }

    record Note(@NotBlank @Size(max = 500) String note) {
    }

    record BankAnswer(BankReply.Result answer) {
    }

    private final Reconciliation reconciliation;
    private final ItemStore items;
    private final Resolutions resolutions;
    private final StaffAccess access;

    ReconciliationController(Reconciliation reconciliation, ItemStore items, Resolutions resolutions, StaffAccess access) {
        this.reconciliation = reconciliation;
        this.items = items;
        this.resolutions = resolutions;
        this.access = access;
    }

    @GetMapping("/reconciliation-runs")
    List<Reconciliation.Run> runs(@AuthenticationPrincipal Staff staff,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int limit) {
        access.require(staff, Permission.VIEW_RECONCILIATION);
        return reconciliation.latest(limit);
    }

    @PostMapping("/reconciliation-runs")
    Reconciliation.Run run(@AuthenticationPrincipal Staff staff, @Valid @RequestBody RunRequest request) {
        access.require(staff, Permission.RECONCILE);
        try {
            return reconciliation.run(request.date());
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "statement_unavailable", "The bank did not send its statement, try again later");
        }
    }

    @GetMapping("/reconciliation-items")
    List<Item> open(@AuthenticationPrincipal Staff staff) {
        access.require(staff, Permission.VIEW_RECONCILIATION);
        return items.open();
    }

    @PostMapping("/reconciliation-items/{id}/resolution")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Approval propose(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Proposal proposal) {
        access.require(staff, Permission.RECONCILE);
        return resolutions.propose(staff, id, proposal.resolution(), proposal.reason());
    }

    @PostMapping("/reconciliation-items/{id}/note")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void note(@AuthenticationPrincipal Staff staff, @PathVariable UUID id, @Valid @RequestBody Note note) {
        access.require(staff, Permission.RECONCILE);
        resolutions.note(staff, id, note.note());
    }

    @PostMapping("/reconciliation-items/{id}/bank-check")
    BankAnswer askBank(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.RECONCILE);
        return new BankAnswer(resolutions.askBank(staff, id));
    }
}
