package com.sergis.resort.service;

import com.sergis.resort.model.AuditEntry;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuditServiceTest {

    private final InMemoryAuditRepository repository = new InMemoryAuditRepository();
    private final AuditService service = new AuditService(repository);

    private final User admin = user(1, "admin", Role.MANAGER);
    private final User manager = user(2, "manager", Role.FRONT_DESK);

    @BeforeEach
    void writeSomeHistory() {
        service.record(admin, "LOGIN_SUCCESS", "USER", 1, "Signed in");
        service.record(admin, "PAYMENT_RECORDED", "RESERVATION", 7, "PHP 1000.00");
        service.record(manager, "USER_UPDATED", "USER", 2, "Renamed");
        service.recordAnonymous("ghost", "LOGIN_FAILED", "USER", null, "Unknown username");
    }

    @Test
    void pagesNewestFirst() throws Exception {
        AuditPage first = service.page(admin, null, null, null, null, 0, 3);

        assertEquals(4, first.total());
        assertEquals(2, first.pageCount());
        assertEquals(3, first.entries().size());
        assertEquals("LOGIN_FAILED", first.entries().get(0).action());

        AuditPage second = service.page(admin, null, null, null, null, 1, 3);
        assertEquals(1, second.entries().size());
        assertEquals("LOGIN_SUCCESS", second.entries().get(0).action());
    }

    @Test
    void filtersByUserActionAndDate() throws Exception {
        assertEquals(2, service.page(admin, null, null, "admin", null, 0, 50).total());
        assertEquals(1, service.page(admin, null, null, "manager", null, 0, 50).total());

        List<AuditEntry> payments = service.page(admin, null, null, null, "PAYMENT", 0, 50).entries();
        assertEquals(1, payments.size());
        assertEquals(7, payments.get(0).entityId());

        LocalDate today = LocalDate.now();
        assertEquals(0, service.page(admin, today.plusDays(1), null, null, null, 0, 50).total());
    }

    @Test
    void requiresTheAuditPermission() {
        assertThrows(AccessDeniedException.class,
                () -> service.page(manager, null, null, null, null, 0, 50));
    }

    @Test
    void rejectsAnInvertedDateRange() throws Exception {
        LocalDate today = LocalDate.now();
        assertThrows(IllegalArgumentException.class,
                () -> service.page(admin, today, today.minusDays(1), null, null, 0, 50));
    }

    private static User user(int id, String username, Role role) {
        return new User(id, username, username, role, true, LocalDateTime.now(), null);
    }
}
