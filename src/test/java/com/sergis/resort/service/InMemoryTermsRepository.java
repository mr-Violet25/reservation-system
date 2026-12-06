package com.sergis.resort.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Records acceptance per account and version so tests can inspect it. */
final class InMemoryTermsRepository implements TermsRepository {

    private final Map<String, LocalDateTime> accepted = new HashMap<>();

    @Override
    public Optional<LocalDateTime> acceptedAt(int userId, String version) {
        return Optional.ofNullable(accepted.get(userId + "|" + version));
    }

    @Override
    public void record(int userId, String version, LocalDateTime at) {
        accepted.put(userId + "|" + version, at);
    }

    int rows() {
        return accepted.size();
    }
}
