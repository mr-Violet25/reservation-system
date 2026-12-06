package com.sergis.resort.service;

import java.time.LocalDateTime;
import java.util.Optional;

/** Persistence for the terms each staff account has accepted. */
public interface TermsRepository {

    /** The moment this account accepted that exact version, if it did. */
    Optional<LocalDateTime> acceptedAt(int userId, String version);

    /** Records (or re-times) acceptance of one version for one account. */
    void record(int userId, String version, LocalDateTime at);
}
