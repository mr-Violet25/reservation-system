package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The role/permission table from the plan, and the gate that enforces it. */
class PermissionMatrixTest {

    private static final Set<Permission> SHARED = EnumSet.of(
            Permission.VIEW_ROOMS, Permission.VIEW_GUESTS, Permission.VIEW_RESERVATIONS,
            Permission.VIEW_TODAY, Permission.VIEW_CALENDAR, Permission.MANAGE_GUESTS,
            Permission.CREATE_RESERVATION, Permission.EDIT_RESERVATION,
            Permission.CANCEL_RESERVATION, Permission.CHECK_IN_OUT,
            Permission.RECORD_PAYMENT, Permission.DISCOUNT_LIMITED);

    @Test
    void frontDeskHasExactlyTheDeskPermissions() {
        assertEquals(SHARED, Role.FRONT_DESK.permissions());
    }

    @Test
    void managerAddsSupervisoryPermissions() {
        Set<Permission> expected = EnumSet.copyOf(SHARED);
        expected.addAll(EnumSet.of(Permission.DISCOUNT_ANY, Permission.REFUND_PAYMENT,
                Permission.MANAGE_ROOMS, Permission.VIEW_REPORTS, Permission.EXPORT_DATA,
                Permission.MANAGE_WEBSITE));
        assertEquals(expected, Role.MANAGER.permissions());
    }

    @Test
    void adminHasEveryPermission() {
        assertEquals(EnumSet.allOf(Permission.class), Role.ADMIN.permissions());
    }

    @Test
    void frontDeskLacksSensitivePermissions() {
        assertFalse(Role.FRONT_DESK.has(Permission.DISCOUNT_ANY));
        assertFalse(Role.FRONT_DESK.has(Permission.REFUND_PAYMENT));
        assertFalse(Role.FRONT_DESK.has(Permission.MANAGE_ROOMS));
        assertFalse(Role.FRONT_DESK.has(Permission.VIEW_REPORTS));
        assertFalse(Role.FRONT_DESK.has(Permission.EXPORT_DATA));
        assertFalse(Role.FRONT_DESK.has(Permission.MANAGE_USERS));
        assertFalse(Role.FRONT_DESK.has(Permission.VIEW_AUDIT_LOG));
        assertFalse(Role.FRONT_DESK.has(Permission.MANAGE_SETTINGS));
    }

    @Test
    void managerLacksAdminOnlyPermissions() {
        assertFalse(Role.MANAGER.has(Permission.MANAGE_USERS));
        assertFalse(Role.MANAGER.has(Permission.VIEW_AUDIT_LOG));
        assertFalse(Role.MANAGER.has(Permission.MANAGE_SETTINGS));
        assertTrue(Role.MANAGER.has(Permission.REFUND_PAYMENT));
    }

    @Test
    void permissionSetsCannotBeMutated() {
        assertThrows(UnsupportedOperationException.class,
                () -> Role.FRONT_DESK.permissions().add(Permission.MANAGE_USERS));
    }

    @Test
    void authzAllowsAPermittedRole() {
        assertDoesNotThrow(() -> Authz.require(user(Role.FRONT_DESK, true), Permission.CREATE_RESERVATION));
    }

    @Test
    void authzRejectsANonPermittedRole() {
        assertThrows(AccessDeniedException.class,
                () -> Authz.require(user(Role.FRONT_DESK, true), Permission.MANAGE_USERS));
    }

    @Test
    void authzRejectsADeactivatedAccount() {
        assertThrows(AccessDeniedException.class,
                () -> Authz.require(user(Role.ADMIN, false), Permission.MANAGE_USERS));
    }

    @Test
    void authzRejectsAMissingActor() {
        assertThrows(AccessDeniedException.class, () -> Authz.require(null, Permission.VIEW_TODAY));
    }

    private static User user(Role role, boolean active) {
        return new User(1, "actor", "Test Actor", role, active, LocalDateTime.now(), null);
    }
}
