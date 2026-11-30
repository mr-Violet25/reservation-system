package com.sergis.resort.service;

/**
 * Append-only persistence for the audit trail. There is no update or delete: history is
 * never rewritten.
 */
public interface AuditRepository {

    /**
     * @param userId   null only for a failure on an unknown username
     * @param details  short human-readable description; never passwords or hashes
     */
    void insert(Integer userId, String username, String action,
                String entity, Integer entityId, String details);
}
