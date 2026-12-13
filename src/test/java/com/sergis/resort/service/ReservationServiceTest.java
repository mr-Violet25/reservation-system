package com.sergis.resort.service;

import com.sergis.resort.model.Guest;
import com.sergis.resort.model.HousekeepingStatus;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReservationServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    private InMemoryRoomRepository rooms;
    private InMemoryGuestRepository guests;
    private InMemoryReservationRepository reservations;
    private InMemoryPaymentRepository payments;
    private InMemorySettingsRepository settings;
    private InMemoryRoomBlockRepository blocks;
    private InMemoryRateRuleRepository rateRules;
    private InMemoryAuditRepository auditRepository;
    private InMemoryHousekeepingRepository housekeeping;
    private MutableClock clock;
    private ReservationService service;

    private Room room101;
    private Room villa;
    private Guest guest;
    private User frontDesk;
    private User manager;

    @BeforeEach
    void setUp() {
        rooms = new InMemoryRoomRepository();
        guests = new InMemoryGuestRepository();
        reservations = new InMemoryReservationRepository();
        payments = new InMemoryPaymentRepository();
        settings = new InMemorySettingsRepository();
        blocks = new InMemoryRoomBlockRepository();
        rateRules = new InMemoryRateRuleRepository();
        auditRepository = new InMemoryAuditRepository();
        housekeeping = new InMemoryHousekeepingRepository();
        clock = new MutableClock(Instant.parse("2026-11-30T08:00:00Z"));

        service = new ReservationService(rooms, guests, reservations, payments, settings,
                blocks, rateRules, new AuditService(auditRepository),
                new ImmediateTransactionRunner(), clock, housekeeping);

        room101 = rooms.seed("Room 101", "Standard Room", 2, "2500.00");
        villa = rooms.seed("Villa Sergi", "Villa", 8, "12000.00");
        guest = guests.seed("Maria Santos");
        frontDesk = user(1, "desk", Role.FRONT_DESK);
        manager = user(2, "manager", Role.MANAGER);
        reservations.registerRoomName(room101.id(), room101.name());
    }

    @Test
    void pricesTheRoomRateTimesTheNights() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);

        assertEquals(new BigDecimal("7500.00"), created.subtotal());
        assertEquals(new BigDecimal("7500.00"), created.total());
        assertEquals(3, created.nights());
        assertEquals(ReservationStatus.CONFIRMED, created.status());
    }

    @Test
    void appliesTheDiscountAndRoundsHalfUp() throws Exception {
        Reservation created = service.create(manager, guest.id(), villa.id(), TODAY.plusDays(1),
                TODAY.plusDays(4), 4, new BigDecimal("33.33"), null, null);

        assertEquals(new BigDecimal("36000.00"), created.subtotal());
        assertEquals(new BigDecimal("24001.20"), created.total());
    }

    @Test
    void frontDeskMayNotExceedTheConfiguredDiscountLimit() {
        assertThrows(AccessDeniedException.class,
                () -> create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2,
                        new BigDecimal("11")));
    }

    @Test
    void frontDeskMayUseTheLimitItself() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2,
                new BigDecimal("10"));
        assertEquals(new BigDecimal("6750.00"), created.total());
    }

    @Test
    void managerMayApplyAnyDiscount() throws Exception {
        Reservation created = service.create(manager, guest.id(), room101.id(), TODAY.plusDays(1),
                TODAY.plusDays(4), 2, new BigDecimal("25"), null, null);
        assertEquals(new BigDecimal("5625.00"), created.total());
    }

    @Test
    void aDiscountOutsideZeroToHundredIsRejected() {
        assertThrows(BookingException.class,
                () -> service.create(manager, guest.id(), room101.id(), TODAY.plusDays(1),
                        TODAY.plusDays(4), 2, new BigDecimal("101"), null, null));
        assertThrows(BookingException.class,
                () -> service.create(manager, guest.id(), room101.id(), TODAY.plusDays(1),
                        TODAY.plusDays(4), 2, new BigDecimal("-1"), null, null));
    }

    @Test
    void checkOutOnOrBeforeCheckInIsRejected() {
        assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(2), TODAY.plusDays(2), 2, null));
        assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(3), TODAY.plusDays(2), 2, null));
    }

    @Test
    void checkInInThePastIsRejected() {
        assertThrows(BookingException.class,
                () -> create(room101, TODAY.minusDays(1), TODAY.plusDays(1), 2, null));
    }

    @Test
    void moreGuestsThanTheRoomSleepsIsRejected() {
        assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 3, null));
    }

    @Test
    void inactiveRoomsCannotBeBooked() {
        rooms.setActive(room101.id(), false);
        assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2, null));
    }

    @Test
    void anOverlappingStayIsRejectedAndNotStored() throws Exception {
        create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);

        BookingException error = assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(3), TODAY.plusDays(6), 2, null));
        assertTrue(error.getMessage().contains("already booked"));
        assertEquals(1, reservations.countsByStatus(TODAY, TODAY.plusDays(30)).get(ReservationStatus.CONFIRMED));
    }

    @Test
    void aNewBookingUsesTheStandardTimesFromSettings() throws Exception {
        settings.setCheckInTime(java.time.LocalTime.of(15, 0));

        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2, null);

        assertEquals(java.time.LocalTime.of(15, 0), created.checkInTime());
        assertEquals(java.time.LocalTime.of(12, 0), created.checkOutTime());
    }

    @Test
    void timesDoNotChangeNightsOrThePrice() throws Exception {
        Reservation morning = service.create(frontDesk, guest.id(), room101.id(),
                TODAY.plusDays(1), java.time.LocalTime.of(9, 0),
                TODAY.plusDays(3), java.time.LocalTime.of(8, 0), 2, null, null, null);
        Reservation evening = service.create(frontDesk, guest.id(), villa.id(),
                TODAY.plusDays(1), java.time.LocalTime.of(18, 0),
                TODAY.plusDays(3), java.time.LocalTime.of(23, 0), 2, null, null, null);

        assertEquals(morning.nights(), evening.nights());
        assertEquals(new BigDecimal("5000.00"), morning.subtotal());
        assertEquals(new BigDecimal("24000.00"), evening.subtotal());
    }

    @Test
    void theSameDayIsAllowedWhenTheEarlierGuestLeavesInTime() throws Exception {
        service.create(frontDesk, guest.id(), room101.id(), TODAY.plusDays(1),
                java.time.LocalTime.of(14, 0), TODAY.plusDays(4),
                java.time.LocalTime.of(12, 0), 2, null, null, null);

        Reservation second = service.create(frontDesk, guest.id(), room101.id(),
                TODAY.plusDays(4), java.time.LocalTime.of(14, 0), TODAY.plusDays(6),
                java.time.LocalTime.of(12, 0), 2, null, null, null);

        assertEquals(TODAY.plusDays(4), second.checkIn());
    }

    @Test
    void aLateCheckoutBlocksAnEarlierSameDayArrival() throws Exception {
        service.create(frontDesk, guest.id(), room101.id(), TODAY.plusDays(1),
                java.time.LocalTime.of(14, 0), TODAY.plusDays(4),
                java.time.LocalTime.of(15, 0), 2, null, null, null);

        BookingException error = assertThrows(BookingException.class,
                () -> service.create(frontDesk, guest.id(), room101.id(), TODAY.plusDays(4),
                        java.time.LocalTime.of(14, 0), TODAY.plusDays(6),
                        java.time.LocalTime.of(12, 0), 2, null, null, null));
        assertTrue(error.getMessage().contains("already booked"));
    }

    @Test
    void timeAwareAvailabilityHidesARoomWithALateCheckout() throws Exception {
        service.create(frontDesk, guest.id(), room101.id(), TODAY.plusDays(1),
                java.time.LocalTime.of(14, 0), TODAY.plusDays(4),
                java.time.LocalTime.of(15, 0), 2, null, null, null);

        List<Room> tooEarly = service.availableRooms(frontDesk, TODAY.plusDays(4),
                java.time.LocalTime.of(14, 0), TODAY.plusDays(6),
                java.time.LocalTime.of(12, 0), null);
        List<Room> afterCheckout = service.availableRooms(frontDesk, TODAY.plusDays(4),
                java.time.LocalTime.of(16, 0), TODAY.plusDays(6),
                java.time.LocalTime.of(12, 0), null);

        assertTrue(tooEarly.stream().noneMatch(room -> room.id() == room101.id()));
        assertTrue(afterCheckout.stream().anyMatch(room -> room.id() == room101.id()));
    }

    @Test
    void checkInBeforeTheScheduledTimeNeedsAManagerOverride() throws Exception {
        Reservation created = create(room101, TODAY, TODAY.plusDays(2), 2, null);
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test",
                frontDesk.id());

        assertThrows(BookingException.class, () -> service.checkIn(frontDesk, created.id(), null));
        service.checkIn(manager, created.id(), "Guest arrived early");

        assertEquals(ReservationStatus.CHECKED_IN,
                reservations.findById(created.id()).orElseThrow().status());
    }

    @Test
    void backToBackStaysAreAllowed() throws Exception {
        create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        Reservation second = create(room101, TODAY.plusDays(4), TODAY.plusDays(6), 2, null);
        assertEquals(TODAY.plusDays(4), second.checkIn());
    }

    @Test
    void cancelledStaysDoNotBlockTheRoom() throws Exception {
        Reservation first = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        service.cancel(frontDesk, first.id());

        Reservation second = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        assertEquals(ReservationStatus.CONFIRMED, second.status());
    }

    @Test
    void checkedOutStaysDoNotBlockTheRoom() throws Exception {
        Reservation first = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(first.id(), first.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, first.id(), null);
        service.checkOut(frontDesk, first.id());

        Reservation second = create(room101, TODAY.plusDays(2), TODAY.plusDays(5), 2, null);
        assertEquals(ReservationStatus.CONFIRMED, second.status());
    }

    @Test
    void editingIgnoresTheReservationItself() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);

        Reservation updated = service.update(frontDesk, created.id(), room101.id(),
                TODAY.plusDays(1), TODAY.plusDays(4), 2, null, "late arrival");
        assertEquals("late arrival", updated.notes());
        assertEquals(created.total(), updated.total());
    }

    @Test
    void editingIntoAnotherStayIsRejected() throws Exception {
        create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        Reservation other = create(room101, TODAY.plusDays(5), TODAY.plusDays(7), 2, null);

        assertThrows(BookingException.class, () -> service.update(frontDesk, other.id(), room101.id(),
                TODAY.plusDays(3), TODAY.plusDays(6), 2, null, null));
    }

    @Test
    void editingAnInHouseStayCannotMoveTheRoom() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        assertThrows(BookingException.class, () -> service.update(manager, created.id(), villa.id(),
                TODAY.plusDays(1), TODAY.plusDays(3), 2, null, null));
    }

    @Test
    void frontDeskCannotChangeAnInHouseStaysDates() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        assertThrows(AccessDeniedException.class, () -> service.update(frontDesk, created.id(),
                room101.id(), TODAY.plusDays(1), TODAY.plusDays(2), 2, null, null));
    }

    @Test
    void managerCanShortenAnInHouseStay() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        Reservation shortened = service.update(manager, created.id(), room101.id(),
                TODAY.plusDays(1), TODAY.plusDays(2), 2, null, null);
        assertEquals(1, shortened.nights());
        assertEquals(new BigDecimal("2500.00"), shortened.total());
        assertEquals(ReservationStatus.CHECKED_IN, shortened.status());
    }

    @Test
    void aManagerCanShortenAnInHouseStayToAnEarlierCheckoutTime() throws Exception {
        Reservation created = create(room101, TODAY, TODAY.plusDays(3), 2, null);
        clock.advance(Duration.ofHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test",
                frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        Reservation shortened = service.update(manager, created.id(), room101.id(), TODAY,
                java.time.LocalTime.of(14, 0), TODAY.plusDays(3),
                java.time.LocalTime.of(10, 0), 2, null, null);

        assertTrue(shortened.checkOutAt().isBefore(created.checkOutAt()));
        assertEquals(created.total(), shortened.total());
        assertEquals(ReservationStatus.CHECKED_IN, shortened.status());
    }

    @Test
    void anInHouseStayCannotBeExtended() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        assertThrows(BookingException.class, () -> service.update(manager, created.id(),
                room101.id(), TODAY.plusDays(1), TODAY.plusDays(5), 2, null, null));
    }

    @Test
    void inHouseGuestsCannotBeCancelled() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        assertThrows(BookingException.class, () -> service.cancel(frontDesk, created.id()));
    }

    @Test
    void aPendingBookingNeedsHalfTheTotalBeforeItCanBeConfirmed() throws Exception {
        Reservation pending = reservations.seed(guest.id(), room101.id(),
                TODAY.plusDays(1), TODAY.plusDays(3), ReservationStatus.PENDING,
                new BigDecimal("5000.00"), new BigDecimal("5000.00"));

        BookingException error = assertThrows(BookingException.class,
                () -> service.confirm(frontDesk, pending.id()));
        assertTrue(error.getMessage().contains("50% downpayment"));

        payments.insert(pending.id(), new BigDecimal("2500.00"), PaymentMethod.CASH,
                "OR-1", "downpayment", frontDesk.id());
        service.confirm(frontDesk, pending.id());

        assertEquals(ReservationStatus.CONFIRMED,
                reservations.findById(pending.id()).orElseThrow().status());
    }

    @Test
    void cancellingTwiceIsRejected() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        service.cancel(frontDesk, created.id());
        assertThrows(BookingException.class, () -> service.cancel(frontDesk, created.id()));
    }

    @Test
    void aStatusRaceTellsTheUserToRefresh() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        reservations.forceStatusConflict(true);

        BookingException error = assertThrows(BookingException.class,
                () -> service.cancel(frontDesk, created.id()));
        assertTrue(error.getMessage().contains("changed by someone else"));
    }

    @Test
    void frontDeskCannotCheckInBeforeTheArrivalDate() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        assertThrows(BookingException.class, () -> service.checkIn(frontDesk, created.id(), null));
    }

    @Test
    void aManagerOverrideNeedsAReason() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        assertThrows(BookingException.class, () -> service.checkIn(manager, created.id(), "  "));
    }

    @Test
    void aManagerOverrideIsAppliedAndAudited() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(manager, created.id(), "Guest arrived a day early");

        assertEquals(ReservationStatus.CHECKED_IN,
                reservations.findById(created.id()).orElseThrow().status());
        assertTrue(auditRepository.last().details().contains("Checked in early"));
    }

    @Test
    void checkingInOnTheArrivalDayNeedsNoOverride() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);

        assertEquals(ReservationStatus.CHECKED_IN,
                reservations.findById(created.id()).orElseThrow().status());
    }

    @Test
    void anArrivalAfterTheScheduledTimeChecksInWithoutAnOverride() throws Exception {
        Reservation created = create(room101, TODAY, TODAY.plusDays(2), 2, null);
        clock.advance(Duration.ofHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test",
                frontDesk.id());

        service.checkIn(frontDesk, created.id(), null);

        assertEquals(ReservationStatus.CHECKED_IN,
                reservations.findById(created.id()).orElseThrow().status());
    }

    @Test
    void checkingOutNeedsAnInHouseGuest() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        assertThrows(BookingException.class, () -> service.checkOut(frontDesk, created.id()));
    }

    @Test
    void aDepositIsRecordedWithTheBooking() throws Exception {
        Reservation created = service.create(frontDesk, guest.id(), room101.id(), TODAY.plusDays(1),
                TODAY.plusDays(4), 2, null, null,
                new InitialDeposit(new BigDecimal("1000"), PaymentMethod.CASH, "OR-123"));

        assertEquals(new BigDecimal("1000.00"), payments.sumForReservation(created.id()));
        assertTrue(auditRepository.entries().stream()
                .anyMatch(entry -> entry.action().equals(ReservationService.PAYMENT_RECORDED)
                        && entry.details().contains("Initial deposit")));
    }

    @Test
    void aNonPositiveDepositIsRejected() {
        assertThrows(BookingException.class, () -> service.create(frontDesk, guest.id(), room101.id(),
                TODAY.plusDays(1), TODAY.plusDays(4), 2, null, null,
                new InitialDeposit(BigDecimal.ZERO, PaymentMethod.CASH, null)));
    }

    @Test
    void aMissingActorIsRejected() {
        assertThrows(AccessDeniedException.class, () -> service.create(null, guest.id(), room101.id(),
                TODAY.plusDays(1), TODAY.plusDays(4), 2, null, null, null));
    }

    @Test
    void theLifecycleIsAudited() throws Exception {
        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);
        clock.advance(Duration.ofDays(1).plusHours(7));
        payments.insert(created.id(), created.total(), PaymentMethod.CASH, "OR", "test", frontDesk.id());
        service.checkIn(frontDesk, created.id(), null);
        service.checkOut(frontDesk, created.id());

        assertTrue(auditRepository.hasAction(ReservationService.RESERVATION_CREATED));
        assertTrue(auditRepository.hasAction(ReservationService.RESERVATION_CHECKED_IN));
        assertTrue(auditRepository.hasAction(ReservationService.RESERVATION_CHECKED_OUT));
    }

    @Test
    void todayListsArrivalsDeparturesInHouseAndFreeRooms() throws Exception {
        Reservation arrival = create(room101, TODAY, TODAY.plusDays(2), 2, null);
        reservations.seed(guest.id(), villa.id(), TODAY.minusDays(1), TODAY,
                ReservationStatus.CHECKED_IN, new BigDecimal("12000.00"), new BigDecimal("12000.00"));

        TodaySnapshot snapshot = service.today(frontDesk);

        assertEquals(TODAY, snapshot.date());
        assertEquals(1, snapshot.arrivals().size());
        assertEquals(arrival.id(), snapshot.arrivals().get(0).id());
        assertEquals(1, snapshot.departures().size());
        assertEquals(1, snapshot.inHouse().size());
        assertEquals(1, snapshot.roomsAvailableTonight());
    }

    @Test
    void guestHistoryListsOnlyThatGuestsBookingsNewestFirst() throws Exception {
        Reservation later = create(room101, TODAY, TODAY.plusDays(2), 2, null);
        Reservation sooner = create(villa, TODAY.plusDays(1), TODAY.plusDays(3), 2, null);
        reservations.seed(guest.id() + 1, room101.id(), TODAY.plusDays(4),
                TODAY.plusDays(5), ReservationStatus.CONFIRMED,
                new BigDecimal("2500.00"), BigDecimal.ZERO);

        List<ReservationListItem> items = service.history(frontDesk, guest.id());

        assertEquals(2, items.size());
        assertEquals(sooner.id(), items.get(0).id());
        assertEquals(later.id(), items.get(1).id());
    }

    @Test
    void calendarListsOnlyOccupyingStaysInTheWindow() throws Exception {
        Reservation confirmed = create(villa, TODAY, TODAY.plusDays(2), 2, null);
        Reservation cancelled = create(room101, TODAY, TODAY.plusDays(2), 2, null);
        service.cancel(frontDesk, cancelled.id());
        reservations.seed(guest.id(), room101.id(), TODAY.minusDays(3), TODAY,
                ReservationStatus.CHECKED_OUT, new BigDecimal("7500.00"), new BigDecimal("7500.00"));

        List<ReservationListItem> items = service.calendar(frontDesk, TODAY, TODAY.plusDays(14));

        assertEquals(1, items.size());
        assertEquals(confirmed.id(), items.get(0).id());
    }

    @Test
    void todayRequiresTheTodayPermission() {
        User deactivated = new User(9, "old", "Old", Role.FRONT_DESK, false,
                LocalDateTime.now(), null);
        assertThrows(AccessDeniedException.class, () -> service.today(deactivated));
    }

    @Test
    void anOutOfOrderRoomIsNotOfferedOrBookable() throws Exception {
        housekeeping.set(room101.id(), HousekeepingStatus.OUT_OF_ORDER, null);

        List<Room> available = service.availableRooms(frontDesk, TODAY.plusDays(1),
                TODAY.plusDays(3), null);
        assertTrue(available.stream().noneMatch(room -> room.id() == room101.id()));

        BookingException error = assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2, null));
        assertTrue(error.getMessage().contains("out of order"));
    }

    @Test
    void aDirtyRoomIsSellableAgainOnceItIsCleaned() throws Exception {
        housekeeping.set(room101.id(), HousekeepingStatus.DIRTY, null);
        assertTrue(service.availableRooms(frontDesk, TODAY.plusDays(1), TODAY.plusDays(3), null)
                .stream().noneMatch(room -> room.id() == room101.id()));
        assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2, null));

        housekeeping.set(room101.id(), HousekeepingStatus.INSPECTED, null);
        assertTrue(service.availableRooms(frontDesk, TODAY.plusDays(1), TODAY.plusDays(3), null)
                .stream().anyMatch(room -> room.id() == room101.id()));
        assertEquals(ReservationStatus.CONFIRMED,
                create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2, null).status());
    }

    @Test
    void editingKeepsTheReservationsRoomWhenHousekeepingIsDirty() throws Exception {
        Reservation booking = create(room101, TODAY.plusDays(5), TODAY.plusDays(7), 2, null);
        housekeeping.set(room101.id(), HousekeepingStatus.DIRTY, null);

        List<Room> available = service.availableRooms(frontDesk, TODAY.plusDays(5),
                TODAY.plusDays(7), booking.id());

        assertTrue(available.stream().anyMatch(room -> room.id() == room101.id()));
        service.update(frontDesk, booking.id(), room101.id(), TODAY.plusDays(5),
                TODAY.plusDays(8), 2, BigDecimal.ZERO, null);
    }

    @Test
    void aMaintenanceBlockPreventsBookingThoseDates() throws Exception {
        blocks.seed(room101.id(), room101.name(), TODAY.plusDays(2), TODAY.plusDays(4),
                "Repainting");

        BookingException error = assertThrows(BookingException.class,
                () -> create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2, null));
        assertTrue(error.getMessage().contains("out of service"));
        assertEquals(0, reservations.countsByStatus(TODAY, TODAY.plusDays(30))
                .get(ReservationStatus.CONFIRMED));
    }

    @Test
    void aBlockedRoomIsNotOfferedForThoseDates() throws Exception {
        blocks.seed(room101.id(), room101.name(), TODAY.plusDays(1), TODAY.plusDays(5),
                "Air conditioning repair");

        List<Room> available = service.availableRooms(frontDesk, TODAY.plusDays(2),
                TODAY.plusDays(3), null);

        assertTrue(available.stream().noneMatch(room -> room.id() == room101.id()));
        assertTrue(available.stream().anyMatch(room -> room.id() == villa.id()));
    }

    @Test
    void aSeasonalRulePricesOnlyTheNightsItCovers() throws Exception {
        rateRules.seed("Holy Week", null, null, TODAY.plusDays(2), TODAY.plusDays(3), "20");

        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(4), 2, null);

        // 2500 + 3000 + 2500
        assertEquals(new BigDecimal("8000.00"), created.subtotal());
    }

    @Test
    void serviceChargeAndTaxAreAppliedAfterTheDiscount() throws Exception {
        settings.setServiceChargePercent("10");
        settings.setTaxPercent("12");

        Reservation created = create(room101, TODAY.plusDays(1), TODAY.plusDays(3), 2,
                new BigDecimal("10"));

        // 5000 room - 10% = 4500; service 10% = 450; tax 12% of 4950 = 594; total 5544.
        assertEquals(new BigDecimal("4500.00"), created.discountedRoomTotal());
        assertEquals(new BigDecimal("450.00"), created.serviceCharge());
        assertEquals(new BigDecimal("594.00"), created.taxAmount());
        assertEquals(new BigDecimal("5544.00"), created.total());
    }

    @Test
    void theQuoteShowsTheSameChargesAsTheSavedBooking() throws Exception {
        settings.setTaxPercent("12");

        ReservationQuote quote = service.quote(frontDesk, room101.id(), TODAY.plusDays(1),
                TODAY.plusDays(3), BigDecimal.ZERO);

        assertEquals(new BigDecimal("5000.00"), quote.subtotal());
        assertEquals(new BigDecimal("600.00"), quote.taxAmount());
        assertEquals(new BigDecimal("5600.00"), quote.total());
    }

    @Test
    void everyFeatureUsesTheInjectedToday() throws Exception {
        // Booking today is allowed because "today" comes from the clock, not the system date.
        Reservation created = create(room101, TODAY, TODAY.plusDays(2), 2, null);
        assertEquals(TODAY, created.checkIn());
        assertFalse(created.status() == ReservationStatus.CANCELLED);
    }

    private Reservation create(Room room, LocalDate in, LocalDate out, int numGuests,
                               BigDecimal discount) throws Exception {
        return service.create(frontDesk, guest.id(), room.id(), in, out, numGuests, discount,
                null, null);
    }

    private static User user(int id, String username, Role role) {
        return new User(id, username, username, role, true, LocalDateTime.now(), null);
    }
}
