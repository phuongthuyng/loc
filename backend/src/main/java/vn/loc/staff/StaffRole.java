package vn.loc.staff;

import static vn.loc.staff.Permission.*;

import java.util.List;
import java.util.Set;

public enum StaffRole {
    SUPPORT(VIEW_TRANSACTIONS, VIEW_MERCHANTS, ASK_IDENTITY),
    OPERATIONS(VIEW_TRANSACTIONS, VIEW_LEDGER, VIEW_RECONCILIATION, VIEW_MERCHANTS, VIEW_SETTLEMENTS, SUSPEND_MERCHANTS,
            HANDLE_DISPUTES, HOLD_SETTLEMENTS, ASK_IDENTITY),
    APPLICATION_REVIEWER(VIEW_MERCHANTS, REVIEW_CUSTOMERS, REVIEW_MERCHANTS),
    FRAUD_ANALYST(VIEW_TRANSACTIONS, VIEW_MERCHANTS, SUSPEND_MERCHANTS, ASK_IDENTITY),
    ACCOUNTANT(VIEW_TRANSACTIONS, VIEW_LEDGER, VIEW_RECONCILIATION, VIEW_MERCHANTS, VIEW_SETTLEMENTS, HANDLE_DISPUTES,
            RECONCILE, MANAGE_SETTLEMENTS, HOLD_SETTLEMENTS),
    ADMIN(Permission.values());

    private final Set<Permission> permissions;

    StaffRole(Permission... permissions) {
        this.permissions = Set.of(permissions);
    }

    List<Permission> permissions() {
        return permissions.stream().sorted().toList();
    }

    public boolean may(Permission permission) {
        return permissions.contains(permission);
    }
}
