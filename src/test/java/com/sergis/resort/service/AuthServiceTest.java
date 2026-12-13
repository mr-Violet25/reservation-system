package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.security.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceTest {

    private InMemoryUserRepository users;
    private InMemoryAuditRepository auditRepository;
    private PasswordHasher hasher;
    private MutableClock clock;
    private AuthService auth;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        auditRepository = new InMemoryAuditRepository();
        hasher = new PasswordHasher();
        clock = new MutableClock(Instant.parse("2026-11-30T08:00:00Z"));
        auth = new AuthService(users, new AuditService(auditRepository), hasher, clock);
    }

    @Test
    void firstRunWhileThereAreNoUsers() {
        assertTrue(auth.isFirstRun());
        admin();
        assertFalse(auth.isFirstRun());
    }

    @Test
    void firstRunCreatesAnActiveAdminAndIsAudited() throws Exception {
        User admin = admin();
        assertEquals(Role.MANAGER, admin.role());
        assertTrue(admin.active());
        assertEquals("admin", admin.username());
        assertTrue(auditRepository.hasAction(AuthService.USER_CREATED));
    }

    @Test
    void firstRunCannotRunTwice() throws Exception {
        admin();
        assertThrows(BookingException.class,
                () -> auth.createFirstAdmin("second", "Second Admin", "password123"));
    }

    @Test
    void firstRunRejectsAShortPassword() {
        assertThrows(BookingException.class,
                () -> auth.createFirstAdmin("admin", "Admin", "short"));
        assertTrue(auth.isFirstRun());
    }

    @Test
    void loginSucceedsAndRecordsTheTime() throws Exception {
        User admin = admin();
        User loggedIn = auth.login("admin", "password123");

        assertEquals(admin.id(), loggedIn.id());
        assertEquals(java.time.LocalDateTime.now(clock), loggedIn.lastLogin());
        assertTrue(users.findById(admin.id()).orElseThrow().lastLogin() != null);
        assertTrue(auditRepository.hasAction(AuthService.LOGIN_SUCCESS));
    }

    @Test
    void loginWithAWrongPasswordShowsTheGenericMessage() throws Exception {
        admin();
        BookingException error = assertThrows(BookingException.class,
                () -> auth.login("admin", "wrong-password"));
        assertEquals(AuthService.INVALID_CREDENTIALS_MESSAGE, error.getMessage());
        assertTrue(auditRepository.hasAction(AuthService.LOGIN_FAILED));
    }

    @Test
    void loginWithAnUnknownUsernameShowsTheSameMessage() {
        BookingException error = assertThrows(BookingException.class,
                () -> auth.login("nobody", "whatever123"));
        assertEquals(AuthService.INVALID_CREDENTIALS_MESSAGE, error.getMessage());
    }

    @Test
    void fiveFailuresLockTheUsernameForFiveMinutes() throws Exception {
        admin();
        for (int attempt = 0; attempt < AuthService.MAX_CONSECUTIVE_FAILURES; attempt++) {
            assertThrows(BookingException.class, () -> auth.login("admin", "wrong-password"));
        }

        BookingException locked = assertThrows(BookingException.class,
                () -> auth.login("admin", "password123"));
        assertEquals(AuthService.LOCKED_OUT_MESSAGE, locked.getMessage());

        clock.advance(Duration.ofMinutes(5));
        User user = auth.login("admin", "password123");
        assertEquals("admin", user.username());
    }

    @Test
    void aSuccessfulLoginResetsTheFailureCount() throws Exception {
        admin();
        for (int attempt = 0; attempt < 4; attempt++) {
            assertThrows(BookingException.class, () -> auth.login("admin", "wrong-password"));
        }
        auth.login("admin", "password123");

        for (int attempt = 0; attempt < 4; attempt++) {
            assertThrows(BookingException.class, () -> auth.login("admin", "wrong-password"));
        }
        // Four more failures after the reset must still leave the account usable.
        assertEquals("admin", auth.login("admin", "password123").username());
    }

    @Test
    void deactivatedAccountsCannotLogIn() throws Exception {
        User admin = admin();
        users.setActive(admin.id(), false);
        BookingException error = assertThrows(BookingException.class,
                () -> auth.login("admin", "password123"));
        assertEquals(AuthService.INVALID_CREDENTIALS_MESSAGE, error.getMessage());
    }

    @Test
    void changePasswordRequiresTheCurrentPassword() throws Exception {
        User admin = admin();
        assertThrows(BookingException.class,
                () -> auth.changePassword(admin, "wrong-password", "new-password-1"));
    }

    @Test
    void changePasswordEnforcesThePolicy() throws Exception {
        User admin = admin();
        assertThrows(BookingException.class,
                () -> auth.changePassword(admin, "password123", "short"));
    }

    @Test
    void changePasswordReplacesTheHashAndIsAudited() throws Exception {
        User admin = admin();
        auth.changePassword(admin, "password123", "brand-new-pass");

        assertTrue(auditRepository.hasAction(AuthService.PASSWORD_CHANGED));
        assertEquals("admin", auth.login("admin", "brand-new-pass").username());
        assertThrows(BookingException.class, () -> auth.login("admin", "password123"));
    }

    @Test
    void changePasswordRejectsReusingTheCurrentPassword() throws Exception {
        User admin = admin();
        BookingException error = assertThrows(BookingException.class,
                () -> auth.changePassword(admin, "password123", "password123"));
        assertNotEquals("", error.getMessage());
    }

    @Test
    void aDeactivatedAccountEndsItsOpenSession() throws Exception {
        User admin = admin();
        users.setActive(admin.id(), false);

        AccessDeniedException error = assertThrows(AccessDeniedException.class,
                () -> auth.revalidate(admin));
        assertTrue(error.getMessage().contains("deactivated"));
    }

    @Test
    void aRoleChangeEndsTheOpenSession() throws Exception {
        User admin = admin();
        users.updateProfile(admin.id(), "Admin User", Role.FRONT_DESK);

        AccessDeniedException error = assertThrows(AccessDeniedException.class,
                () -> auth.revalidate(admin));
        assertTrue(error.getMessage().contains("role"));
    }

    @Test
    void anUnchangedAccountStaysSignedIn() throws Exception {
        User admin = admin();

        assertEquals(admin.id(), auth.revalidate(admin).id());
    }

    private User admin() {
        try {
            return auth.createFirstAdmin("admin", "Admin User", "password123");
        } catch (BookingException e) {
            throw new AssertionError(e);
        }
    }
}
