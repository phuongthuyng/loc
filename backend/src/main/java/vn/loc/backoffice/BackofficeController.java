package vn.loc.backoffice;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.loc.shared.Vietnam;
import vn.loc.staff.Permission;
import vn.loc.staff.Staff;
import vn.loc.staff.StaffAccess;

/** Pages of the staff portal that read from several modules and change nothing. */
@RestController
@RequestMapping("/api/v1/staff")
class BackofficeController {

    private final Overview overview;
    private final Customers customers;
    private final Journal journal;
    private final StaffAccess access;

    BackofficeController(Overview overview, Customers customers, Journal journal, StaffAccess access) {
        this.overview = overview;
        this.customers = customers;
        this.journal = journal;
        this.access = access;
    }

    @GetMapping("/overview")
    Overview.View overview(@AuthenticationPrincipal Staff staff) {
        return overview.of(staff);
    }

    @GetMapping("/customers")
    List<Customers.Line> customers(@AuthenticationPrincipal Staff staff,
            @RequestParam(defaultValue = "") @Size(max = 100) String query,
            @RequestParam(defaultValue = "ALL") Customers.Filter filter,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        access.require(staff, Permission.VIEW_TRANSACTIONS);
        return customers.search(query.strip(), filter, limit);
    }

    @GetMapping("/customers/{id}")
    Customers.Detail customer(@AuthenticationPrincipal Staff staff, @PathVariable UUID id) {
        access.require(staff, Permission.VIEW_TRANSACTIONS);
        return customers.open(staff, id);
    }

    @GetMapping("/journal")
    Journal.Day journal(@AuthenticationPrincipal Staff staff, @RequestParam(required = false) LocalDate date,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
        access.require(staff, Permission.VIEW_LEDGER);
        return journal.of(date == null ? Vietnam.today() : date, limit);
    }
}
