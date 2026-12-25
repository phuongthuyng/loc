package vn.loc.transaction;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.bank.BankReply;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

@RestController
@RequestMapping("/api/v1/staff/transfers")
class StaffTransferController {

    record BankAnswer(BankReply.Result answer) {
    }

    private final TransferLookup lookup;
    private final StaffAccess access;

    StaffTransferController(TransferLookup lookup, StaffAccess access) {
        this.lookup = lookup;
        this.access = access;
    }

    @GetMapping
    List<TransferLookup.Line> latest(@AuthenticationPrincipal Staff staff,
            @RequestParam(defaultValue = "") List<TransactionStatus> status, @RequestParam(required = false) UUID userId,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.VIEW_TRANSACTIONS);
        return lookup.latest(status, userId, limit);
    }

    /** Journal entries are left out for employees who may not see the ledger. */
    @GetMapping("/{reference}")
    TransferLookup.Detail get(@AuthenticationPrincipal Staff staff, @PathVariable String reference) {
        access.require(staff, Permission.VIEW_TRANSACTIONS);
        var detail = lookup.detail(reference);
        return staff.role().may(Permission.VIEW_LEDGER) ? detail
                : new TransferLookup.Detail(detail.transfer(), detail.userId(), detail.userName(), detail.history(), List.of());
    }

    @PostMapping("/{reference}/bank-check")
    BankAnswer askBank(@AuthenticationPrincipal Staff staff, @PathVariable String reference) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return new BankAnswer(lookup.askBank(staff, reference));
    }
}
