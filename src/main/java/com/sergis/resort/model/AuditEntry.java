package com.sergis.resort.model;

import java.time.LocalDateTime;

/**
 * One row of the audit trail.
 *
 * @param userId   null only for a failed login by an unknown username
 * @param action   e.g. RESERVATION_CREATED, PAYMENT_RECORDED, LOGIN_FAILED
 * @param entity   e.g. RESERVATION, ROOM, USER
 * @param entityId id of the affected row, when there is one
 * @param details  short human-readable description; never passwords or hashes
 */
public record AuditEntry(
        long id,
        LocalDateTime at,
        Integer userId,
        String username,
        String action,
        String entity,
        Integer entityId,
        String details) {
}
