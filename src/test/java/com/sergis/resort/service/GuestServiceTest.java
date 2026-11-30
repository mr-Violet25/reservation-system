package com.sergis.resort.service;

import com.sergis.resort.model.Guest;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuestServiceTest {

    private InMemoryGuestRepository guests;
    private InMemoryAuditRepository auditRepository;
    private GuestService service;
    private User frontDesk;

    @BeforeEach
    void setUp() {
        guests = new InMemoryGuestRepository();
        auditRepository = new InMemoryAuditRepository();
        service = new GuestService(guests, new AuditService(auditRepository));
        frontDesk = new User(1, "desk", "Desk", Role.FRONT_DESK, true, LocalDateTime.now(), null);
    }

    @Test
    void createsAGuestAndAudits() throws Exception {
        Guest guest = service.create(frontDesk, "Maria Santos", "0917 000 0000",
                "maria@example.com", "Allergic to seafood");

        assertEquals("Maria Santos", guest.fullName());
        assertEquals(GuestService.GUEST_CREATED, auditRepository.last().action());
    }

    @Test
    void aNameIsRequired() {
        assertThrows(BookingException.class,
                () -> service.create(frontDesk, "  ", null, null, null));
    }

    @Test
    void anObviousBadEmailIsRejected() {
        assertThrows(BookingException.class,
                () -> service.create(frontDesk, "Maria Santos", null, "not-an-email", null));
    }

    @Test
    void updatesAreAudited() throws Exception {
        Guest guest = service.create(frontDesk, "Maria Santos", null, null, null);
        service.update(frontDesk, guest.id(), "Maria Santos-Cruz", "0917", null, null);

        assertEquals("Maria Santos-Cruz", guests.findById(guest.id()).orElseThrow().fullName());
        assertEquals(GuestService.GUEST_UPDATED, auditRepository.last().action());
    }

    @Test
    void updatingAMissingGuestIsRejected() {
        assertThrows(BookingException.class,
                () -> service.update(frontDesk, 99, "Nobody", null, null, null));
    }

    @Test
    void searchMatchesNamePhoneOrEmail() throws Exception {
        service.create(frontDesk, "Maria Santos", "0917 111 2222", "maria@example.com", null);
        service.create(frontDesk, "Juan Dela Cruz", "0918 333 4444", "juan@example.com", null);

        assertEquals(1, service.search(frontDesk, "maria").size());
        assertEquals(1, service.search(frontDesk, "333").size());
        assertEquals(2, service.search(frontDesk, "").size());
    }

    @Test
    void aDeactivatedUserCannotEditGuests() {
        User inactive = new User(9, "old", "Old", Role.FRONT_DESK, false, LocalDateTime.now(), null);
        assertThrows(AccessDeniedException.class,
                () -> service.create(inactive, "Maria Santos", null, null, null));
        assertThrows(AccessDeniedException.class, () -> service.search(inactive, "Maria"));
        assertTrue(guests.search("", 10).isEmpty());
    }
}
