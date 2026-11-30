package com.sergis.resort.service;

import com.sergis.resort.model.AuditEntry;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Writes the audit trail. Call from every service method that changes data, with a short
 * human-readable description of what changed. Passwords, hashes and full guest profiles
 * never go in {@code details}.
 */
public final class AuditService {

    private final AuditRepository repository;

    public AuditService(AuditRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    /**
     * One page of the trail, newest first, only for users allowed to read it.
     *
     * @param from     first day to include, or null for no lower bound
     * @param to       last day to include, or null for no upper bound
     * @param username matches usernames containing this text; null or blank for all
     * @param action   matches actions containing this text; null or blank for all
     */
    public AuditPage page(User actor, LocalDate from, LocalDate to, String username,
                          String action, int pageIndex, int pageSize)
            throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_AUDIT_LOG);
        if (from != null && to != null && to.isBefore(from)) {
            throw new IllegalArgumentException("The end date must not be before the start date.");
        }
        int size = Math.max(1, Math.min(pageSize, 200));
        int index = Math.max(0, pageIndex);
        String userFilter = blankToNull(username);
        String actionFilter = blankToNull(action);

        List<AuditEntry> entries = repository.page(from, to, userFilter, actionFilter,
                index * size, size);
        return new AuditPage(entries, repository.count(from, to, userFilter, actionFilter),
                index, size);
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** Records an action performed by a known user. */
    public void record(User actor, String action, String entity, Integer entityId, String details) {
        if (actor == null) {
            throw new IllegalArgumentException("A known actor is required; use recordAnonymous");
        }
        repository.insert(actor.id(), actor.username(), requireAction(action), entity, entityId, details);
    }

    /** Records an event with no known user, such as a failed login for an unknown username. */
    public void recordAnonymous(String username, String action, String entity,
                                Integer entityId, String details) {
        repository.insert(null, username, requireAction(action), entity, entityId, details);
    }

    private static String requireAction(String action) {
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("An audit action is required");
        }
        return action;
    }
}
