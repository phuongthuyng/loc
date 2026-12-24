package vn.loc.paymentgateway;

import java.util.Set;

enum MerchantRole {
    OWNER(Permission.values()),
    MANAGER(Permission.VIEW, Permission.CREATE_PAYMENT, Permission.REFUND, Permission.VIEW_SETTLEMENTS),
    ACCOUNTANT(Permission.VIEW, Permission.VIEW_SETTLEMENTS),
    STAFF(Permission.VIEW, Permission.CREATE_PAYMENT);

    /** MANAGE covers the application, the payout account, API keys, webhooks and members. */
    enum Permission {
        VIEW, CREATE_PAYMENT, REFUND, VIEW_SETTLEMENTS, MANAGE
    }

    private final Set<Permission> permissions;

    MerchantRole(Permission... permissions) {
        this.permissions = Set.of(permissions);
    }

    boolean may(Permission permission) {
        return permissions.contains(permission);
    }
}
