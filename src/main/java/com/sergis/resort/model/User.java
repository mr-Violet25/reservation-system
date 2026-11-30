package com.sergis.resort.model;

import java.time.LocalDateTime;

/**
 * A staff login. The password hash is deliberately not part of this record so it cannot
 * leak into the UI or a log line.
 *
 * @param active false for deactivated accounts, which are kept for audit history
 */
public record User(
        int id,
        String username,
        String fullName,
        Role role,
        boolean active,
        LocalDateTime createdAt,
        LocalDateTime lastLogin) {
}
