package com.sergis.resort.security;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;

import java.util.Objects;

/**
 * The logged-in user for one session. Passed explicitly to services rather than kept in a
 * global, so a service can never accidentally act as the wrong person.
 */
public final class Session {

    private final User user;

    public Session(User user) {
        this.user = Objects.requireNonNull(user, "user");
    }

    public User user() {
        return user;
    }

    public boolean can(Permission permission) {
        return user.active() && user.role().has(permission);
    }
}
