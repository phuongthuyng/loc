package vn.loc.staff;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import vn.loc.shared.ApiException;

/** Checks a permission and leaves a trace of every refusal. */
@Component
public class StaffAccess {

    private final AuditLog audit;
    private final TransactionTemplate transaction;

    StaffAccess(AuditLog audit, TransactionTemplate transaction) {
        this.audit = audit;
        this.transaction = transaction;
    }

    public void require(Staff staff, Permission permission) {
        if (!staff.role().may(permission)) {
            transaction.executeWithoutResult(status ->
                    audit.byStaff(staff, "ACCESS_DENIED", "PERMISSION", permission, null, null, null));
            throw new ApiException(HttpStatus.FORBIDDEN, "not_allowed", "Your role may not do this");
        }
    }
}
