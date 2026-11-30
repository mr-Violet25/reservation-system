package com.sergis.resort.service;

import com.sergis.resort.model.AuditEntry;

import java.time.LocalDate;
import java.util.List;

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

    /**
     * Newest-first page of entries matching the filters. Null filters match everything;
     * {@code from} and {@code to} are inclusive calendar days.
     */
    List<AuditEntry> page(LocalDate from, LocalDate to, String username, String action,
                          int offset, int limit);

    /** Number of entries matching the same filters. */
    int count(LocalDate from, LocalDate to, String username, String action);
}
