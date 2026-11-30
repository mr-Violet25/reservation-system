package com.sergis.resort.service;

import com.sergis.resort.model.User;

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
