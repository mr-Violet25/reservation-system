package com.sergis.resort.service;

import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.RoomBlock;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomBlockServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    private InMemoryRoomBlockRepository blocks;
    private InMemoryRoomRepository rooms;
    private InMemoryReservationRepository reservations;
    private InMemoryAuditRepository audit;
    private RoomBlockService service;
    private User manager;
    private User frontDesk;
    private Room room;

    @BeforeEach
    void setUp() {
        blocks = new InMemoryRoomBlockRepository();
        rooms = new InMemoryRoomRepository();
        reservations = new InMemoryReservationRepository();
        audit = new InMemoryAuditRepository();
        service = new RoomBlockService(blocks, rooms, reservations,
                new AuditService(audit), new MutableClock(Instant.parse("2026-11-30T08:00:00Z")));
        manager = new User(1, "manager", "Manager", Role.MANAGER, true, LocalDateTime.now(), null);
        frontDesk = new User(2, "desk", "Desk", Role.FRONT_DESK, true, LocalDateTime.now(), null);
        room = rooms.seed("Room 101", "Standard Room", 2, "2500.00");
    }

    @Test
    void aManagerCanBlockDatesAndTheChangeIsAudited() throws Exception {
        RoomBlock block = service.create(manager, room.id(), TODAY.plusDays(1),
                TODAY.plusDays(4), "Repainting");

        assertEquals("Repainting", block.reason());
        assertEquals(RoomBlockService.ROOM_BLOCKED, audit.last().action());
        assertEquals(1, service.upcoming(manager).size());
    }

    @Test
    void frontDeskCannotBlockDates() {
        assertThrows(AccessDeniedException.class, () -> service.create(frontDesk, room.id(),
                TODAY.plusDays(1), TODAY.plusDays(2), "Repair"));
    }

    @Test
    void aBlockThatRunsIntoAGuestStayIsRefused() {
        reservations.seed(1, room.id(), TODAY.plusDays(2), TODAY.plusDays(4),
                ReservationStatus.CONFIRMED, new BigDecimal("5000"), new BigDecimal("5000"));

        BookingException error = assertThrows(BookingException.class,
                () -> service.create(manager, room.id(), TODAY.plusDays(1),
                        TODAY.plusDays(3), "Repair"));
        assertTrue(error.getMessage().contains("guest booked"));
    }

    @Test
    void theSameDatesCannotBeBlockedTwice() throws Exception {
        service.create(manager, room.id(), TODAY.plusDays(1), TODAY.plusDays(3), "Repair");

        assertThrows(BookingException.class, () -> service.create(manager, room.id(),
                TODAY.plusDays(2), TODAY.plusDays(4), "Repainting"));
    }

    @Test
    void aBlockNeedsAReasonAndAForwardRange() {
        assertThrows(BookingException.class, () -> service.create(manager, room.id(),
                TODAY.plusDays(1), TODAY.plusDays(2), "  "));
        assertThrows(BookingException.class, () -> service.create(manager, room.id(),
                TODAY.plusDays(2), TODAY.plusDays(2), "Repair"));
    }

    @Test
    void removingABlockMakesTheRoomBookableAgain() throws Exception {
        RoomBlock block = service.create(manager, room.id(), TODAY.plusDays(1),
                TODAY.plusDays(3), "Repair");

        service.remove(manager, block.id());

        assertEquals(0, service.upcoming(manager).size());
        assertEquals(RoomBlockService.ROOM_UNBLOCKED, audit.last().action());
    }
}
