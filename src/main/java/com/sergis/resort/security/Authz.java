package com.sergis.resort.security;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;
import com.sergis.resort.service.AccessDeniedException;

/**
 * The single place that decides whether an action is allowed. Hiding a button in the UI
 * is a convenience; this check is the actual security boundary.
 */
public final class Authz {

    private Authz() {
    }

    /**
     * @throws AccessDeniedException when the actor is missing, deactivated or lacks the permission
     */
    public static void require(User actor, Permission permission) throws AccessDeniedException {
        if (actor == null) {
            throw new AccessDeniedException("You must be logged in to do that.");
        }
        if (!actor.active()) {
            throw new AccessDeniedException("Your account is deactivated.");
        }
        if (!actor.role().has(permission)) {
            throw new AccessDeniedException("Your role does not allow this action.");
        }
    }
}
