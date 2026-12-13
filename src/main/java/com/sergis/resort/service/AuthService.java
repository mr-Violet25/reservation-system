package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.security.PasswordHasher;
import com.sergis.resort.security.PasswordPolicy;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Login, lockout, first-run administrator creation and self-service password change.
 *
 * <p>Failed attempts are counted per username in memory: five wrong passwords block that
 * username for five minutes. The message shown for a wrong username, a wrong password and a
 * deactivated account is identical so it cannot be used to discover valid accounts.
 */
public final class AuthService {

    public static final int MAX_CONSECUTIVE_FAILURES = 5;
    public static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password.";
    public static final String LOCKED_OUT_MESSAGE =
            "Too many failed attempts. Please try again in a few minutes.";
    public static final String USER_CREATED = "USER_CREATED";
    public static final String LOGIN_SUCCESS = "LOGIN_SUCCESS";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";

    /** Cap on usernames tracked for lockout, so junk attempts cannot grow forever. */
    private static final int MAX_TRACKED_USERNAMES = 1_000;

    private final UserRepository users;
    private final AuditService audit;
    private final PasswordHasher hasher;
    private final Clock clock;
    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();

    public AuthService(UserRepository users, AuditService audit, PasswordHasher hasher, Clock clock) {
        this.users = Objects.requireNonNull(users, "users");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** True when no account exists yet, so the first administrator must be created. */
    public boolean isFirstRun() {
        return users.countAll() == 0;
    }

    /**
     * Creates the first administrator. Only possible while the users table is empty, because
     * the application has no default account and no other way to bootstrap.
     *
     * @throws BookingException when setup already happened or the input is invalid
     */
    public User createFirstAdmin(String username, String fullName, String password)
            throws BookingException {
        if (!isFirstRun()) {
            throw new BookingException("Setup is already complete; sign in instead.");
        }
        String cleanUsername = requireText(username, "Username", 50);
        String cleanFullName = requireText(fullName, "Full name", 100);
        PasswordPolicy.validate(password);

        int id = users.insert(cleanUsername, cleanFullName, hasher.hash(password), Role.MANAGER);
        User admin = users.findById(id)
                .orElseThrow(() -> new IllegalStateException("The new administrator could not be read back"));

        audit.record(admin, USER_CREATED, "USER", id, "First administrator created: " + cleanUsername);
        return admin;
    }

    /**
     * @throws BookingException with a generic message on any credential failure
     */
    public User login(String username, String password) throws BookingException {
        String attempted = username == null ? "" : username.trim();
        String key = attempted.toLowerCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.now(clock);

        pruneAttempts(now);
        Attempts state = attempts.computeIfAbsent(key, ignored -> new Attempts());
        synchronized (state) {
            if (state.isLocked(now)) {
                audit.recordAnonymous(attempted, LOGIN_FAILED, "USER", null, "Login blocked by lockout");
                throw new BookingException(LOCKED_OUT_MESSAGE);
            }
            if (state.lockedUntil != null) {
                state.clear();
            }
        }

        var credentials = users.findCredentialsByUsername(attempted);
        if (credentials.isEmpty()) {
            registerFailure(state, now);
            audit.recordAnonymous(attempted, LOGIN_FAILED, "USER", null, "Unknown username");
            throw new BookingException(INVALID_CREDENTIALS_MESSAGE);
        }

        User user = credentials.get().user();
        if (!user.active()) {
            registerFailure(state, now);
            audit.recordAnonymous(attempted, LOGIN_FAILED, "USER", user.id(), "Account deactivated");
            throw new BookingException(INVALID_CREDENTIALS_MESSAGE);
        }
        if (!hasher.verify(password, credentials.get().passwordHash())) {
            registerFailure(state, now);
            audit.recordAnonymous(attempted, LOGIN_FAILED, "USER", user.id(), "Wrong password");
            throw new BookingException(INVALID_CREDENTIALS_MESSAGE);
        }

        attempts.remove(key);
        users.touchLastLogin(user.id(), now);
        audit.record(user, LOGIN_SUCCESS, "USER", user.id(), "Signed in");
        return new User(user.id(), user.username(), user.fullName(), user.role(),
                user.active(), user.createdAt(), now);
    }

    /**
     * Re-reads the signed-in account so a running session cannot outlive the decisions made
     * about it. A deactivated account or a changed role ends the session; otherwise the
     * snapshot the console is holding would keep the old permissions until sign-out.
     *
     * @return the account as it is stored now
     * @throws AccessDeniedException when the session must end
     */
    public User revalidate(User session) throws AccessDeniedException {
        if (session == null) {
            throw new AccessDeniedException("You must be logged in to that.");
        }
        User current = users.findById(session.id())
                .orElseThrow(() -> new AccessDeniedException(
                        "Your account no longer exists. Please sign in again."));
        if (!current.active()) {
            throw new AccessDeniedException(
                    "Your account was deactivated. Please sign in again.");
        }
        if (current.role() != session.role()) {
            throw new AccessDeniedException(
                    "Your role was changed. Please sign in again.");
        }
        return current;
    }

    /**
     * Changes the acting user's own password after re-checking the current one.
     */
    public void changePassword(User actor, String currentPassword, String newPassword)
            throws BookingException, AccessDeniedException {
        if (actor == null) {
            throw new AccessDeniedException("You must be logged in to do that.");
        }
        UserCredentials credentials = users.findCredentialsByUsername(actor.username())
                .orElseThrow(() -> new BookingException("Your account could not be found."));

        if (!hasher.verify(currentPassword, credentials.passwordHash())) {
            throw new BookingException("Your current password is incorrect.");
        }
        PasswordPolicy.validate(newPassword);
        if (hasher.verify(newPassword, credentials.passwordHash())) {
            throw new BookingException("The new password must be different from the current one.");
        }

        users.updatePasswordHash(actor.id(), hasher.hash(newPassword));
        audit.record(actor, PASSWORD_CHANGED, "USER", actor.id(), "Changed own password");
    }

    /**
     * Keeps the lockout map bounded. Cleared attempts go first; under a flood of
     * distinct usernames, unlocked entries are dropped and active lockouts stay.
     */
    private void pruneAttempts(LocalDateTime now) {
        if (attempts.size() <= MAX_TRACKED_USERNAMES) {
            return;
        }
        attempts.entrySet().removeIf(entry -> {
            Attempts state = entry.getValue();
            synchronized (state) {
                return !state.isLocked(now) && state.failures == 0;
            }
        });
        if (attempts.size() > MAX_TRACKED_USERNAMES) {
            attempts.entrySet().removeIf(entry -> {
                Attempts state = entry.getValue();
                synchronized (state) {
                    return !state.isLocked(now);
                }
            });
        }
    }

    private void registerFailure(Attempts state, LocalDateTime now) {
        synchronized (state) {
            state.failures++;
            if (state.failures >= MAX_CONSECUTIVE_FAILURES) {
                state.lockedUntil = now.plusMinutes(5);
            }
        }
    }

    private static String requireText(String value, String label, int maxLength)
            throws BookingException {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty()) {
            throw new BookingException(label + " is required.");
        }
        if (clean.length() > maxLength) {
            throw new BookingException(label + " must be at most " + maxLength + " characters.");
        }
        return clean;
    }

    /** Consecutive failure count plus the moment an active lockout ends. */
    private static final class Attempts {
        private int failures;
        private LocalDateTime lockedUntil;

        private boolean isLocked(LocalDateTime now) {
            return lockedUntil != null && now.isBefore(lockedUntil);
        }

        private void clear() {
            failures = 0;
            lockedUntil = null;
        }
    }
}
