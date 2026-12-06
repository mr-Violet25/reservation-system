package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TermsServiceTest {

    private static final String VERSION = "1.0";

    private MutableClock clock;
    private InMemoryTermsRepository repository;
    private InMemoryAuditRepository auditEntries;
    private TermsService terms;

    private final User ana = new User(1, "ana", "Ana Cruz", Role.FRONT_DESK, true,
            LocalDateTime.parse("2026-11-01T09:00:00"), null);
    private final User ben = new User(2, "ben", "Ben Reyes", Role.MANAGER, true, null, null);

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-01T08:00:00Z"));
        repository = new InMemoryTermsRepository();
        auditEntries = new InMemoryAuditRepository();
        terms = new TermsService(repository, new AuditService(auditEntries), clock);
    }

    @Test
    void anAccountStartsWithoutAcceptance() {
        assertFalse(terms.hasAccepted(ana, VERSION));
        assertTrue(terms.acceptedAt(ana, VERSION).isEmpty());
        assertEquals(0, repository.rows());
    }

    @Test
    void acceptingStoresTheTimeAndWritesAudit() {
        LocalDateTime at = terms.accept(ana, VERSION);

        assertEquals(LocalDateTime.now(clock), at);
        assertEquals(Optional.of(at), terms.acceptedAt(ana, VERSION));
        assertTrue(terms.hasAccepted(ana, VERSION));
        assertEquals(1, repository.rows());

        assertEquals(TermsService.TERMS_ACCEPTED, auditEntries.last().action());
        assertEquals("USER", auditEntries.last().entity());
        assertEquals(ana.id(), auditEntries.last().entityId());
        assertTrue(auditEntries.last().details().contains(VERSION));
    }

    @Test
    void acceptanceOfOneVersionDoesNotCoverAnother() {
        terms.accept(ana, VERSION);

        assertFalse(terms.hasAccepted(ana, "1.1"));
        assertTrue(terms.acceptedAt(ana, "1.1").isEmpty());
    }

    @Test
    void acceptanceIsPerAccount() {
        terms.accept(ana, VERSION);

        assertTrue(terms.hasAccepted(ana, VERSION));
        assertFalse(terms.hasAccepted(ben, VERSION));
    }

    @Test
    void acceptingAgainRefreshesTheTimeWithoutDuplicatingTheRow() {
        LocalDateTime first = terms.accept(ana, VERSION);
        clock.advance(Duration.ofDays(3));
        LocalDateTime second = terms.accept(ana, VERSION);

        assertTrue(second.isAfter(first));
        assertEquals(Optional.of(second), terms.acceptedAt(ana, VERSION));
        assertEquals(1, repository.rows());
        assertEquals(2, auditEntries.entries().size());
    }

    @Test
    void aBlankVersionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> terms.accept(ana, " "));
        assertFalse(terms.hasAccepted(ana, " "));
        assertTrue(terms.acceptedAt(ana, "").isEmpty());
        assertEquals(0, repository.rows());
    }

    @Test
    void anUnknownAccountCannotAccept() {
        assertThrows(NullPointerException.class, () -> terms.accept(null, VERSION));
        assertFalse(terms.hasAccepted(null, VERSION));
    }
}
