package com.sergis.resort.model;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Staff role and the permissions it grants. The matrix is fixed by the plan:
 * roles are the only source of permissions, there is no per-user override.
 */
public enum Role {

    FRONT_DESK(
            Permission.VIEW_ROOMS,
            Permission.VIEW_GUESTS,
            Permission.VIEW_RESERVATIONS,
            Permission.VIEW_TODAY,
            Permission.VIEW_CALENDAR,
            Permission.MANAGE_GUESTS,
            Permission.CREATE_RESERVATION,
            Permission.EDIT_RESERVATION,
            Permission.CANCEL_RESERVATION,
            Permission.CHECK_IN_OUT,
            Permission.RECORD_PAYMENT,
            Permission.DISCOUNT_LIMITED),

    MANAGER(
            Permission.VIEW_ROOMS,
            Permission.VIEW_GUESTS,
            Permission.VIEW_RESERVATIONS,
            Permission.VIEW_TODAY,
            Permission.VIEW_CALENDAR,
            Permission.MANAGE_GUESTS,
            Permission.CREATE_RESERVATION,
            Permission.EDIT_RESERVATION,
            Permission.CANCEL_RESERVATION,
            Permission.CHECK_IN_OUT,
            Permission.RECORD_PAYMENT,
            Permission.DISCOUNT_LIMITED,
            Permission.DISCOUNT_ANY,
            Permission.REFUND_PAYMENT,
            Permission.MANAGE_ROOMS,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_DATA,
            Permission.MANAGE_WEBSITE),

    ADMIN(
            Permission.VIEW_ROOMS,
            Permission.VIEW_GUESTS,
            Permission.VIEW_RESERVATIONS,
            Permission.VIEW_TODAY,
            Permission.VIEW_CALENDAR,
            Permission.MANAGE_GUESTS,
            Permission.CREATE_RESERVATION,
            Permission.EDIT_RESERVATION,
            Permission.CANCEL_RESERVATION,
            Permission.CHECK_IN_OUT,
            Permission.RECORD_PAYMENT,
            Permission.DISCOUNT_LIMITED,
            Permission.DISCOUNT_ANY,
            Permission.REFUND_PAYMENT,
            Permission.MANAGE_ROOMS,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_DATA,
            Permission.MANAGE_USERS,
            Permission.VIEW_AUDIT_LOG,
            Permission.MANAGE_SETTINGS,
            Permission.MANAGE_WEBSITE);

    private final Set<Permission> permissions;

    Role(Permission... permissions) {
        Set<Permission> granted = EnumSet.noneOf(Permission.class);
        Collections.addAll(granted, permissions);
        this.permissions = Collections.unmodifiableSet(granted);
    }

    public Set<Permission> permissions() {
        return permissions;
    }

    public boolean has(Permission permission) {
        return permissions.contains(permission);
    }
}
