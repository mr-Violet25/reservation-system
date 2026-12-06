package com.sergis.resort.service;

import com.sergis.resort.model.User;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Per-account acceptance of the terms of use. The version is passed in by the UI so this
 * service stays independent of the presentation layer; what matters here is that the granted
 * version and the current version are compared exactly.
 */
public final class TermsService {

    public static final String TERMS_ACCEPTED = "TERMS_ACCEPTED";

    private final TermsRepository repository;
    private final AuditService audit;
    private final Clock clock;

    public TermsService(TermsRepository repository, AuditService audit, Clock clock) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean hasAccepted(User user, String version) {
        return acceptedAt(user, version).isPresent();
    }

    public Optional<LocalDateTime> acceptedAt(User user, String version) {
        if (user == null || version == null || version.isBlank()) {
            return Optional.empty();
        }
        return repository.acceptedAt(user.id(), version);
    }

    /** Records acceptance and leaves an audit line naming the account and version. */
    public LocalDateTime accept(User actor, String version) {
        Objects.requireNonNull(actor, "actor");
        if (version == null || version.isBlank()) {
            throw new IllegalArgumentException("A terms version is required");
        }
        LocalDateTime at = LocalDateTime.now(clock);
        repository.record(actor.id(), version, at);
        audit.record(actor, TERMS_ACCEPTED, "USER", actor.id(),
                "Accepted terms version " + version);
        return at;
    }
}
