package com.sergis.resort.service;

import com.sergis.resort.model.AuditEntry;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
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

    @Override
    public List<AuditEntry> page(LocalDate from, LocalDate to, String username, String action,
                                 int offset, int limit) {
        return matches(from, to, username, action)
                .sorted(Comparator.comparingLong(AuditEntry::id).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    @Override
    public int count(LocalDate from, LocalDate to, String username, String action) {
        return (int) matches(from, to, username, action).count();
    }

    private java.util.stream.Stream<AuditEntry> matches(LocalDate from, LocalDate to,
                                                        String username, String action) {
        return entries.stream()
                .filter(entry -> from == null || !entry.at().toLocalDate().isBefore(from))
                .filter(entry -> to == null || !entry.at().toLocalDate().isAfter(to))
                .filter(entry -> username == null || entry.username().contains(username))
                .filter(entry -> action == null || entry.action().contains(action));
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
