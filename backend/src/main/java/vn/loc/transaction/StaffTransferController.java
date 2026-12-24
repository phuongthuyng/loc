package vn.loc.transaction;

import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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

    /** Journal entries are left out for employees who may not see the ledger. */
    @GetMapping("/{reference}")
    TransferLookup.Detail get(@AuthenticationPrincipal Staff staff, @PathVariable String reference) {
        access.require(staff, Permission.VIEW_TRANSACTIONS);
        var detail = lookup.detail(reference);
        return staff.role().may(Permission.VIEW_LEDGER) ? detail
                : new TransferLookup.Detail(detail.transfer(), detail.history(), List.of());
    }

    @PostMapping("/{reference}/bank-check")
    BankAnswer askBank(@AuthenticationPrincipal Staff staff, @PathVariable String reference) {
        access.require(staff, Permission.HANDLE_DISPUTES);
        return new BankAnswer(lookup.askBank(staff, reference));
    }
}
