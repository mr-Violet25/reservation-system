package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;
import com.sergis.resort.security.PasswordHasher;
import com.sergis.resort.security.PasswordPolicy;

import java.util.List;
import java.util.Objects;

/**
 * Staff account administration. Every operation requires {@link Permission#MANAGE_USERS}
 * and is audited.
 *
 * <p>Safeguards: an administrator cannot change their own role or deactivate themselves,
 * and the last active administrator can never be deactivated or demoted. Accounts are
 * deactivated rather than deleted so the audit trail stays intact.
 */
public final class UserService {

    public static final String USER_CREATED = "USER_CREATED";
    public static final String USER_UPDATED = "USER_UPDATED";
    public static final String USER_ACTIVATED = "USER_ACTIVATED";
    public static final String USER_DEACTIVATED = "USER_DEACTIVATED";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";

    private final UserRepository users;
    private final AuditService audit;
    private final PasswordHasher hasher;

    public UserService(UserRepository users, AuditService audit, PasswordHasher hasher) {
        this.users = Objects.requireNonNull(users, "users");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
    }

    public List<User> list(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_USERS);
        return users.findAll();
    }

    public User create(User actor, String username, String fullName, Role role, String password)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_USERS);
        String cleanUsername = requireText(username, "Username", 50);
        String cleanFullName = requireText(fullName, "Full name", 100);
        if (role == null) {
            throw new BookingException("Choose a role.");
        }
        PasswordPolicy.validate(password);
        if (users.findByUsername(cleanUsername).isPresent()) {
            throw new BookingException("That username is already taken.");
        }

        int id = users.insert(cleanUsername, cleanFullName, hasher.hash(password), role);
        audit.record(actor, USER_CREATED, "USER", id, "Created " + cleanUsername + " as " + role);
        return users.findById(id)
                .orElseThrow(() -> new IllegalStateException("The new user could not be read back"));
    }

    /** Changes a user's display name and role. */
    public void update(User actor, int userId, String fullName, Role newRole)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_USERS);
        User target = requireTarget(userId);
        String cleanFullName = requireText(fullName, "Full name", 100);
        if (newRole == null) {
            throw new BookingException("Choose a role.");
        }

        boolean isSelf = target.id() == actor.id();
        if (isSelf && newRole != target.role()) {
            throw new AccessDeniedException("You cannot change your own role.");
        }
        if (isDemotingLastAdmin(target, newRole)) {
            throw new BookingException("The last active administrator cannot be demoted.");
        }

        users.updateProfile(userId, cleanFullName, newRole);
        audit.record(actor, USER_UPDATED, "USER", userId,
                "Updated " + target.username() + ": role " + target.role() + " -> " + newRole);
    }

    public void resetPassword(User actor, int userId, String newPassword)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_USERS);
        User target = requireTarget(userId);
        PasswordPolicy.validate(newPassword);

        users.updatePasswordHash(userId, hasher.hash(newPassword));
        audit.record(actor, PASSWORD_RESET, "USER", userId,
                "Password reset for " + target.username());
    }

    public void setActive(User actor, int userId, boolean active)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_USERS);
        User target = requireTarget(userId);

        if (target.active() == active) {
            throw new BookingException("That account is already " + (active ? "active." : "deactivated."));
        }
        if (!active && target.id() == actor.id()) {
            throw new AccessDeniedException("You cannot deactivate your own account.");
        }
        if (!active && target.role() == Role.ADMIN && users.countActiveAdmins() <= 1) {
            throw new BookingException("The last active administrator cannot be deactivated.");
        }

        users.setActive(userId, active);
        audit.record(actor, active ? USER_ACTIVATED : USER_DEACTIVATED, "USER", userId,
                target.username() + (active ? " activated" : " deactivated"));
    }

    private boolean isDemotingLastAdmin(User target, Role newRole) {
        return target.active()
                && target.role() == Role.ADMIN
                && newRole != Role.ADMIN
                && users.countActiveAdmins() <= 1;
    }

    private User requireTarget(int userId) throws BookingException {
        return users.findById(userId)
                .orElseThrow(() -> new BookingException("That user no longer exists."));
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
}
