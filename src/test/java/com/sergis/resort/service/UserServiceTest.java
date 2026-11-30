package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.security.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserServiceTest {

    private InMemoryUserRepository users;
    private InMemoryAuditRepository auditRepository;
    private PasswordHasher hasher;
    private UserService service;
    private User admin;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        auditRepository = new InMemoryAuditRepository();
        hasher = new PasswordHasher();
        service = new UserService(users, new AuditService(auditRepository), hasher);
        admin = users.seed("admin", "Admin User", Role.ADMIN, true, hasher.hash("password123"));
    }

    @Test
    void listingRequiresManageUsers() {
        User desk = users.seed("desk", "Front Desk", Role.FRONT_DESK, true);
        User manager = users.seed("manager", "Manager", Role.MANAGER, true);

        assertThrows(AccessDeniedException.class, () -> service.list(desk));
        assertThrows(AccessDeniedException.class, () -> service.list(manager));
    }

    @Test
    void adminCanListUsers() throws Exception {
        assertEquals(1, service.list(admin).size());
    }

    @Test
    void createUserStoresAnActiveAccountAndAudits() throws Exception {
        User created = service.create(admin, "desk1", "Desk One", Role.FRONT_DESK, "password123");

        assertEquals(Role.FRONT_DESK, created.role());
        assertTrue(created.active());
        assertTrue(auditRepository.hasAction(UserService.USER_CREATED));
        // The stored hash must actually verify the chosen password.
        assertTrue(hasher.verify("password123",
                users.findCredentialsByUsername("desk1").orElseThrow().passwordHash()));
    }

    @Test
    void createUserRejectsADuplicateUsername() {
        assertThrows(BookingException.class,
                () -> service.create(admin, "admin", "Another", Role.FRONT_DESK, "password123"));
    }

    @Test
    void createUserRejectsAShortPassword() {
        assertThrows(BookingException.class,
                () -> service.create(admin, "desk1", "Desk One", Role.FRONT_DESK, "short"));
    }

    @Test
    void createUserRequiresManageUsers() {
        User manager = users.seed("manager", "Manager", Role.MANAGER, true);
        assertThrows(AccessDeniedException.class,
                () -> service.create(manager, "desk1", "Desk One", Role.FRONT_DESK, "password123"));
    }

    @Test
    void updateChangesNameAndRoleAndAudits() throws Exception {
        User desk = users.seed("desk", "Desk", Role.FRONT_DESK, true);
        service.update(admin, desk.id(), "Desk Renamed", Role.MANAGER);

        User updated = users.findById(desk.id()).orElseThrow();
        assertEquals("Desk Renamed", updated.fullName());
        assertEquals(Role.MANAGER, updated.role());
        assertEquals(UserService.USER_UPDATED, auditRepository.last().action());
    }

    @Test
    void adminCannotChangeTheirOwnRole() {
        assertThrows(AccessDeniedException.class,
                () -> service.update(admin, admin.id(), "Admin User", Role.MANAGER));
    }

    @Test
    void adminCannotDeactivateThemselves() {
        assertThrows(AccessDeniedException.class, () -> service.setActive(admin, admin.id(), false));
    }

    @Test
    void lastActiveAdminCannotBeDemoted() {
        User secondAdmin = users.seed("admin2", "Second Admin", Role.ADMIN, true);
        // Simulates the count dropping to one between the read and the write.
        users.forceActiveAdminCount(1);
        assertThrows(BookingException.class,
                () -> service.update(admin, secondAdmin.id(), "Second Admin", Role.MANAGER));
        assertEquals(Role.ADMIN, users.findById(secondAdmin.id()).orElseThrow().role());
    }

    @Test
    void lastActiveAdminCannotBeDeactivated() {
        User secondAdmin = users.seed("admin2", "Second Admin", Role.ADMIN, true);
        users.forceActiveAdminCount(1);
        assertThrows(BookingException.class,
                () -> service.setActive(admin, secondAdmin.id(), false));
        assertTrue(users.findById(secondAdmin.id()).orElseThrow().active());
    }

    @Test
    void anAdminMayDeactivateAnotherAdminWhenOneRemains() throws Exception {
        User secondAdmin = users.seed("admin2", "Second Admin", Role.ADMIN, true);
        service.setActive(admin, secondAdmin.id(), false);

        assertFalse(users.findById(secondAdmin.id()).orElseThrow().active());
        assertEquals(UserService.USER_DEACTIVATED, auditRepository.last().action());
    }

    @Test
    void resetPasswordStoresANewUsableHashAndAudits() throws Exception {
        User desk = users.seed("desk", "Desk", Role.FRONT_DESK, true, hasher.hash("old-password"));
        service.resetPassword(admin, desk.id(), "new-password-1");

        assertEquals(UserService.PASSWORD_RESET, auditRepository.last().action());
        assertTrue(hasher.verify("new-password-1",
                users.findCredentialsByUsername("desk").orElseThrow().passwordHash()));
    }

    @Test
    void deactivatingAnAlreadyInactiveAccountIsRejected() {
        User desk = users.seed("desk", "Desk", Role.FRONT_DESK, false);
        assertThrows(BookingException.class, () -> service.setActive(admin, desk.id(), false));
    }

    @Test
    void everyMutationWritesAnAuditEntry() throws Exception {
        User desk = service.create(admin, "desk", "Desk", Role.FRONT_DESK, "password123");
        service.update(admin, desk.id(), "Desk Updated", Role.MANAGER);
        service.resetPassword(admin, desk.id(), "another-pass1");
        service.setActive(admin, desk.id(), false);
        service.setActive(admin, desk.id(), true);

        assertTrue(auditRepository.hasAction(UserService.USER_CREATED));
        assertTrue(auditRepository.hasAction(UserService.USER_UPDATED));
        assertTrue(auditRepository.hasAction(UserService.PASSWORD_RESET));
        assertTrue(auditRepository.hasAction(UserService.USER_DEACTIVATED));
        assertTrue(auditRepository.hasAction(UserService.USER_ACTIVATED));
        assertEquals(5, auditRepository.entries().size());
    }
}
