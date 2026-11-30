package com.sergis.resort.service;

import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceTest {

    private InMemoryRoomRepository rooms;
    private InMemoryReservationRepository reservations;
    private ReportService service;
    private User manager;
    private User frontDesk;

    @BeforeEach
    void setUp() {
        rooms = new InMemoryRoomRepository();
        reservations = new InMemoryReservationRepository();
        service = new ReportService(rooms, reservations);
        manager = new User(1, "manager", "Manager", Role.MANAGER, true, LocalDateTime.now(), null);
        frontDesk = new User(2, "desk", "Desk", Role.FRONT_DESK, true, LocalDateTime.now(), null);
    }

    @Test
    void computesOccupancyFromRoomNights() throws Exception {
        rooms.seed("Room 101", "Standard Room", 2, "2500.00");
        rooms.seed("Room 102", "Standard Room", 2, "2500.00");
        // Two rooms over ten nights = 20 available room-nights; a three-night stay = 15%.
        reservations.seed(1, 1, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4),
                ReservationStatus.CONFIRMED, new BigDecimal("7500"), new BigDecimal("7500"));

        ReportSummary summary = service.generate(manager, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 11));

        assertEquals(new BigDecimal("15.0"), summary.occupancyPercent());
        assertEquals(1, summary.reservationCount());
        assertEquals(0, summary.cancellations());
        assertEquals(1, summary.countsByStatus().get(ReservationStatus.CONFIRMED));
    }

    @Test
    void cancelledStaysDoNotCountTowardsOccupancy() throws Exception {
        rooms.seed("Room 101", "Standard Room", 2, "2500.00");
        reservations.seed(1, 1, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11),
                ReservationStatus.CANCELLED, new BigDecimal("25000"), new BigDecimal("25000"));

        ReportSummary summary = service.generate(manager, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 11));

        assertEquals(BigDecimal.ZERO.setScale(1), summary.occupancyPercent());
        assertEquals(1, summary.cancellations());
        assertEquals(1, summary.reservationCount());
    }

    @Test
    void aReversedRangeIsRejected() {
        assertThrows(BookingException.class,
                () -> service.generate(manager, LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 1)));
    }

    @Test
    void frontDeskCannotSeeReports() {
        assertThrows(AccessDeniedException.class,
                () -> service.generate(frontDesk, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11)));
    }

    @Test
    void exportNeedsTheExportPermission(@TempDir Path dir) {
        Path target = dir.resolve("reservations.csv");
        assertThrows(AccessDeniedException.class, () -> service.exportCsv(frontDesk,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11), target));
    }

    @Test
    void exportWritesAUtf8CsvWithTheReservationsInRange(@TempDir Path dir) throws Exception {
        rooms.seed("Room 101", "Standard Room", 2, "2500.00");
        reservations.registerRoomName(1, "Room 101");
        reservations.seed(1, 1, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4),
                ReservationStatus.CONFIRMED, new BigDecimal("7500"), new BigDecimal("6750"));
        Path target = dir.resolve("reservations.csv");

        service.exportCsv(manager, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 11), target);

        List<String> lines = Files.readAllLines(target, StandardCharsets.UTF_8);
        assertTrue(lines.get(0).startsWith("\uFEFFReservation #"), "expected a BOM and header");
        assertEquals(2, lines.size());
        assertTrue(lines.get(1).contains("6750"));
    }
}
