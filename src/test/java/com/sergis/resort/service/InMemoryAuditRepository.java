package com.sergis.resort.service;

import com.sergis.resort.model.AuditEntry;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Captures audit rows so tests can assert that every change is recorded. */
final class InMemoryAuditRepository implements AuditRepository {

    private final List<AuditEntry> entries = new ArrayList<>();
    private long nextId = 1;

    @Override
    public void insert(Integer userId, String username, String action,
                       String entity, Integer entityId, String details) {
        entries.add(new AuditEntry(nextId++, LocalDateTime.now(), userId, username,
                action, entity, entityId, details));
    }

    List<AuditEntry> entries() {
        return List.copyOf(entries);
    }

    boolean hasAction(String action) {
        return entries.stream().anyMatch(entry -> entry.action().equals(action));
    }

    AuditEntry last() {
        if (entries.isEmpty()) {
            throw new AssertionError("No audit entries were written");
        }
        return entries.get(entries.size() - 1);
    }
}
