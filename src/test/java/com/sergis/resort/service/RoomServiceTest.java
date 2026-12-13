package com.sergis.resort.service;

import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomServiceTest {

    private InMemoryRoomRepository rooms;
    private InMemoryReservationRepository reservations;
    private InMemoryAuditRepository auditRepository;
    private RoomService service;
    private User admin;
    private User frontDesk;

    @BeforeEach
    void setUp() {
        rooms = new InMemoryRoomRepository();
        reservations = new InMemoryReservationRepository();
        auditRepository = new InMemoryAuditRepository();
        service = new RoomService(rooms, reservations, new InMemoryRateRuleRepository(),
                new AuditService(auditRepository),
                new MutableClock(java.time.Instant.parse("2026-11-30T08:00:00Z")));
        admin = new User(1, "admin", "Admin", Role.MANAGER, true, LocalDateTime.now(), null);
        frontDesk = new User(2, "desk", "Desk", Role.FRONT_DESK, true, LocalDateTime.now(), null);
    }

    @Test
    void frontDeskCannotManageRooms() {
        assertThrows(AccessDeniedException.class,
                () -> service.create(frontDesk, "Room 999", "Standard", 2, new BigDecimal("1000")));
    }

    @Test
    void createsARoomAndAudits() throws Exception {
        Room room = service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));

        assertEquals("Room 101", room.name());
        assertTrue(room.active());
        assertEquals(RoomService.ROOM_CREATED, auditRepository.last().action());
    }

    @Test
    void roomNamesAreUnique() throws Exception {
        service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));
        assertThrows(BookingException.class,
                () -> service.create(admin, "Room 101", "Family Room", 4, new BigDecimal("3000")));
    }

    @Test
    void capacityAndRateAreValidated() {
        assertThrows(BookingException.class,
                () -> service.create(admin, "Room 1", "Standard", 0, new BigDecimal("1000")));
        assertThrows(BookingException.class,
                () -> service.create(admin, "Room 1", "Standard", 2, new BigDecimal("-1")));
        assertThrows(BookingException.class,
                () -> service.create(admin, "  ", "Standard", 2, new BigDecimal("1000")));
    }

    @Test
    void aRateChangeIsAuditedWithTheOldValue() throws Exception {
        Room room = service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));
        service.update(admin, room.id(), "Room 101", "Standard Room", 2, new BigDecimal("2800"));

        assertTrue(auditRepository.last().details().contains("2500.00 -> 2800.00"));
    }

    @Test
    void aRoomWithUpcomingStaysCannotBeDeactivated() throws Exception {
        Room room = service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));
        reservations.seed(1, room.id(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3),
                ReservationStatus.CONFIRMED, new BigDecimal("5000"), new BigDecimal("5000"));

        assertThrows(BookingException.class, () -> service.setActive(admin, room.id(), false));
        assertTrue(rooms.findById(room.id()).orElseThrow().active());
    }

    @Test
    void aRoomWithoutUpcomingStaysCanBeDeactivated() throws Exception {
        Room room = service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));
        service.setActive(admin, room.id(), false);

        assertEquals(RoomService.ROOM_DEACTIVATED, auditRepository.last().action());
        assertTrue(!rooms.findById(room.id()).orElseThrow().active());
    }

    @Test
    void aCancelledStayDoesNotPreventDeactivation() throws Exception {
        Room room = service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));
        reservations.seed(1, room.id(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3),
                ReservationStatus.CANCELLED, new BigDecimal("5000"), new BigDecimal("5000"));

        service.setActive(admin, room.id(), false);
        assertTrue(!rooms.findById(room.id()).orElseThrow().active());
    }

    @Test
    void viewingRoomsNeedsOnlyTheViewPermission() throws Exception {
        service.create(admin, "Room 101", "Standard Room", 2, new BigDecimal("2500"));
        assertEquals(1, service.list(frontDesk).size());
    }
}
