package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Settings are Admin-only, validated, and audited one line per changed key. */
class SettingsServiceTest {

    private final InMemorySettingsRepository settings = new InMemorySettingsRepository();
    private final InMemoryAuditRepository audit = new InMemoryAuditRepository();
    private final User admin = user(Role.ADMIN);
    private final User manager = user(Role.MANAGER);

    private SettingsService service;

    @BeforeEach
    void setUp() {
        service = new SettingsService(settings, new AuditService(audit));
    }

    @Test
    void savingStoresOnlyWhatChangedAndAuditsIt() throws Exception {
        SystemSettings next = new SystemSettings(new BigDecimal("12"), BigDecimal.ZERO,
                24, 10, 10, settings.icalToken());

        SystemSettings saved = service.save(admin, next);

        assertEquals(0, new BigDecimal("12.00").compareTo(saved.taxPercent()));
        assertEquals(java.util.Set.of("tax_percent"), settings.updates().keySet());
        var entries = audit.page(null, null, null, SettingsService.SETTINGS_UPDATED, 0, 10);
        assertEquals(1, entries.size());
        assertTrue(entries.get(0).details().contains("tax_percent 0 -> 12.00"));
    }

    @Test
    void savingUnchangedValuesWritesNothing() throws Exception {
        SystemSettings current = service.load(admin);

        service.save(admin, current);

        assertTrue(settings.updates().isEmpty());
        assertTrue(audit.page(null, null, null, SettingsService.SETTINGS_UPDATED, 0, 10).isEmpty());
    }

    @Test
    void impossibleValuesAreRejected() {
        assertThrows(BookingException.class, () -> service.save(admin,
                new SystemSettings(new BigDecimal("101"), BigDecimal.ZERO, 24, 10, 10, "")));
        assertThrows(BookingException.class, () -> service.save(admin,
                new SystemSettings(BigDecimal.ZERO, BigDecimal.ZERO, 721, 10, 10, "")));
        assertThrows(BookingException.class, () -> service.save(admin,
                new SystemSettings(BigDecimal.ZERO, BigDecimal.ZERO, 24, 241, 10, "")));
        assertThrows(BookingException.class, () -> service.save(admin,
                new SystemSettings(BigDecimal.ZERO, BigDecimal.ZERO, 24, 10, 101, "")));
        assertTrue(settings.updates().isEmpty());
    }

    @Test
    void onlyAnAdminMayReadOrChangeSettings() {
        assertThrows(AccessDeniedException.class, () -> service.load(manager));
        assertThrows(AccessDeniedException.class, () -> service.save(manager,
                new SystemSettings(BigDecimal.ZERO, BigDecimal.ZERO, 24, 10, 10, "")));
    }

    @Test
    void rotatingTheTokenMakesANewSecretAndAuditsIt() throws Exception {
        String before = service.load(admin).icalToken();

        String token = service.rotateCalendarToken(admin);

        assertNotEquals(before, token);
        assertTrue(token.matches("[0-9a-f]{32}"));
        assertEquals(token, settings.icalToken());
        assertEquals(1, audit.page(null, null, null, SettingsService.ICAL_TOKEN_ROTATED, 0, 10)
                .size());
    }

    private static User user(Role role) {
        return new User(1, role.name().toLowerCase(), role.name(), role, true,
                LocalDateTime.now(), null);
    }
}
