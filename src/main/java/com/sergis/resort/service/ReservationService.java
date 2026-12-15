package com.sergis.resort.service;

import com.sergis.resort.model.Guest;
import com.sergis.resort.model.HousekeepingStatus;
import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.RateRule;
import com.sergis.resort.model.Reservation;
import com.sergis.resort.model.ReservationStatus;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * All reservation rules: availability, pricing, discounts, status transitions and the
 * atomic booking transaction.
 *
 * <p>A stay is half-open {@code [check_in, check_out)}, so a room can be re-let on the day
 * one guest leaves. Only CONFIRMED and CHECKED_IN reservations block a room, and a
 * maintenance block blocks the dates it covers.
 */
public final class ReservationService {

    public static final String RESERVATION_CREATED = "RESERVATION_CREATED";
    public static final String RESERVATION_EDITED = "RESERVATION_EDITED";
    public static final String RESERVATION_CANCELLED = "RESERVATION_CANCELLED";
    public static final String RESERVATION_CONFIRMED = "RESERVATION_CONFIRMED";
    public static final String RESERVATION_CHECKED_IN = "RESERVATION_CHECKED_IN";
    public static final String RESERVATION_CHECKED_OUT = "RESERVATION_CHECKED_OUT";
    public static final String PAYMENT_RECORDED = "PAYMENT_RECORDED";

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final RoomRepository rooms;
    private final GuestRepository guests;
    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final SettingsRepository settings;
    private final RoomBlockRepository blocks;
    private final RateRuleRepository rateRules;
    private final AuditService audit;
    private final TransactionRunner transactions;
    private final Clock clock;
    private final HousekeepingRepository housekeeping;

    public ReservationService(RoomRepository rooms, GuestRepository guests,
                              ReservationRepository reservations, PaymentRepository payments,
                              SettingsRepository settings, RoomBlockRepository blocks,
                              RateRuleRepository rateRules, AuditService audit,
                              TransactionRunner transactions, Clock clock,
                              HousekeepingRepository housekeeping) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.guests = Objects.requireNonNull(guests, "guests");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.payments = Objects.requireNonNull(payments, "payments");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.blocks = Objects.requireNonNull(blocks, "blocks");
        this.rateRules = Objects.requireNonNull(rateRules, "rateRules");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.housekeeping = Objects.requireNonNull(housekeeping, "housekeeping");
    }

    /**
     * Books a room, optionally taking a deposit in the same transaction.
     *
     * @param deposit optional; must be positive and have a method
     * @throws BookingException        bad dates, capacity, inactive room, a maintenance
     *                                 block or an overlap
     * @throws AccessDeniedException   missing permission, or a discount above the actor's limit
     */
    public Reservation create(User actor, int guestId, int roomId, LocalDate checkIn,
                              LocalDate checkOut, int numGuests, BigDecimal discountPercent,
                              String notes, InitialDeposit deposit)
            throws AccessDeniedException, BookingException {
        return create(actor, guestId, roomId, checkIn, defaultCheckInTime(), checkOut,
                defaultCheckOutTime(), numGuests, discountPercent, notes, null, deposit);
    }

    /**
     * Books a room, optionally taking a deposit in the same transaction.
     *
     * @param deposit optional; must be positive and have a method
     * @throws BookingException        bad dates or times, capacity, inactive room, a
     *                                 maintenance block or an overlap
     * @throws AccessDeniedException   missing permission, or a discount above the actor's limit
     */
    /** Backwards-compatible overload that preserves no packages (passes null). */
    public Reservation create(User actor, int guestId, int roomId, LocalDate checkIn,
                              LocalTime checkInTime, LocalDate checkOut, LocalTime checkOutTime,
                              int numGuests, BigDecimal discountPercent,
                              String notes, InitialDeposit deposit)
            throws AccessDeniedException, BookingException {
        return create(actor, guestId, roomId, checkIn, checkInTime, checkOut, checkOutTime,
                numGuests, discountPercent, notes, null, deposit);
    }

    public Reservation create(User actor, int guestId, int roomId, LocalDate checkIn,
                              LocalTime checkInTime, LocalDate checkOut, LocalTime checkOutTime,
                              int numGuests, BigDecimal discountPercent,
                              String notes, String packages, InitialDeposit deposit)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.CREATE_RESERVATION);
        Room room = requireBookableRoom(roomId);
        requireGuest(guestId);
        requireHousekeepingReady(room);
        validateStay(checkIn, checkInTime, checkOut, checkOutTime);
        validateGuests(numGuests, room);
        requireValidDeposit(deposit);
        BigDecimal discount = resolveDiscount(actor, discountPercent);
        requireNotBlocked(room, checkIn, checkOut);
        LocalDateTime checkInAt = checkIn.atTime(checkInTime);
        LocalDateTime checkOutAt = checkOut.atTime(checkOutTime);

        if (reservations.overlapsAt(roomId, checkInAt, checkOutAt, null)) {
            throw conflict(room);
        }

        Charges charges = price(room, checkIn, checkOut, discount);
        // A deposit taken with the booking is still a payment: it may not exceed the total,
        // otherwise the balance goes negative and the overage looks like money owed back.
        if (deposit != null && deposit.amount() != null
                && deposit.amount().compareTo(charges.total()) > 0) {
            throw new BookingException("The deposit cannot be more than the total of "
                    + money(charges.total()) + ".");
        }
        ReservationDraft draft = new ReservationDraft(guestId, roomId, checkIn, checkOut,
                checkInTime, checkOutTime, numGuests,
                charges.subtotal(), discount, charges.serviceCharge(), charges.tax(),
                charges.total(), validateNotes(notes), validatePackages(packages), actor.id());

        return transactions.run(() -> {
            // Locking the room row here is what makes the re-check safe: a second booking of
            // the same room waits until this transaction commits, then sees the new row.
            rooms.lock(roomId);
            Room locked = rooms.findById(roomId)
                    .orElseThrow(() -> new BookingException("That room no longer exists."));
            if (!locked.active()) {
                throw new BookingException(locked.name() + " is not available for booking.");
            }
            requireNotBlocked(locked, checkIn, checkOut);
            requireHousekeepingReady(locked);
            if (reservations.overlapsLockingAt(roomId, checkInAt, checkOutAt, null)) {
                throw conflict(locked);
            }

            int id = reservations.insert(draft);
            audit.record(actor, RESERVATION_CREATED, "RESERVATION", id,
                    describe(locked.name(), checkInAt, checkOutAt, discount));
            if (deposit != null) {
                writeDeposit(actor, id, deposit);
            }
            return reservations.findById(id)
                    .orElseThrow(() -> new BookingException("The reservation could not be read back."));
        });
    }

    /**
     * Edits a CONFIRMED reservation. The overlap check ignores the reservation itself. A
     * CHECKED_IN stay may only have its dates shortened, and only by a Manager.
     */
    public Reservation update(User actor, int reservationId, int roomId, LocalDate checkIn,
                              LocalDate checkOut, int numGuests, BigDecimal discountPercent,
                              String notes)
            throws AccessDeniedException, BookingException {
        return update(actor, reservationId, roomId, checkIn, defaultCheckInTime(), checkOut,
                defaultCheckOutTime(), numGuests, discountPercent, notes);
    }

    /**
     * Edits a CONFIRMED reservation. The overlap check ignores the reservation itself. A
     * CHECKED_IN stay may only have its stay shortened, and only by a Manager.
     */
    /** Backwards-compatible overload that preserves any previously stored packages. */
    public Reservation update(User actor, int reservationId, int roomId, LocalDate checkIn,
                              LocalTime checkInTime, LocalDate checkOut, LocalTime checkOutTime,
                              int numGuests, BigDecimal discountPercent, String notes)
            throws AccessDeniedException, BookingException {
        return update(actor, reservationId, roomId, checkIn, checkInTime, checkOut, checkOutTime,
                numGuests, discountPercent, notes, null);
    }

    public Reservation update(User actor, int reservationId, int roomId, LocalDate checkIn,
                              LocalTime checkInTime, LocalDate checkOut, LocalTime checkOutTime,
                              int numGuests, BigDecimal discountPercent, String notes,
                              String packages)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.EDIT_RESERVATION);
        Reservation existing = requireReservation(reservationId);

        if (existing.status() == ReservationStatus.CHECKED_IN) {
            return shortenStay(actor, existing, roomId, checkIn, checkInTime, checkOut, checkOutTime);
        }
        if (existing.status() != ReservationStatus.CONFIRMED) {
            throw new BookingException("Only confirmed reservations can be edited.");
        }

        Room room = requireBookableRoom(roomId);
        validateStay(checkIn, checkInTime, checkOut, checkOutTime);
        validateGuests(numGuests, room);
        BigDecimal discount = resolveDiscount(actor, discountPercent);
        requireNotBlocked(room, checkIn, checkOut);
        LocalDateTime checkInAt = checkIn.atTime(checkInTime);
        LocalDateTime checkOutAt = checkOut.atTime(checkOutTime);

        if (roomId != existing.roomId()) {
            requireHousekeepingReady(room);
        }
        if (reservations.overlapsAt(roomId, checkInAt, checkOutAt, reservationId)) {
            throw conflict(room);
        }

        Charges charges = price(room, checkIn, checkOut, discount);
        String resolvedPackages = (packages == null) ? existing.packages() : validatePackages(packages);
        Reservation updated = new Reservation(existing.id(), existing.guestId(), roomId, checkIn,
                checkOut, checkInTime, checkOutTime, numGuests,
                charges.subtotal(), discount, charges.serviceCharge(),
                charges.tax(), charges.total(), ReservationStatus.CONFIRMED,
                validateNotes(notes), resolvedPackages, existing.createdBy(), existing.createdAt());

        transactions.run(() -> {
            rooms.lock(roomId);
            if (!rooms.findById(roomId).map(Room::active).orElse(false)) {
                throw new BookingException(room.name() + " is not available for booking.");
            }
            requireNotBlocked(room, checkIn, checkOut);
            if (reservations.overlapsLockingAt(roomId, checkInAt, checkOutAt, reservationId)) {
                throw conflict(room);
            }
            reservations.update(updated);
            audit.record(actor, RESERVATION_EDITED, "RESERVATION", reservationId,
                    describe(room.name(), checkInAt, checkOutAt, discount));
            return null;
        });

        return reservations.findById(reservationId)
                .orElseThrow(() -> new BookingException("The reservation could not be read back."));
    }

    /**
     * Confirms a PENDING online booking once its downpayment has been verified.
     *
     * <p>The website promises a 50% downpayment to hold a room, so at least half of
     * the total must already be in the payment ledger (a verified deposit claim
     * posts one). Without this check a pending booking could be confirmed for free.
     */
    public void confirm(User actor, int reservationId)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.RECORD_PAYMENT);
        Reservation existing = requireReservation(reservationId);
        if (existing.status() != ReservationStatus.PENDING) {
            throw new BookingException("Only pending bookings can be confirmed.");
        }
        BigDecimal paid = payments.sumForReservation(reservationId);
        // An installment plan is settled over time, so it need not reach the 50%
        // downpayment that a normal online booking must cover before confirmation.
        boolean installment = payments.listForReservation(reservationId).stream()
                .anyMatch(payment -> payment.installmentType() == InstallmentType.INSTALLMENT);
        if (!installment) {
            BigDecimal minimum = existing.total()
                    .multiply(BigDecimal.valueOf(50))
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            if (paid.compareTo(minimum) < 0) {
                throw new BookingException("A 50% downpayment (" + money(minimum)
                        + ") must be recorded before this booking can be confirmed; "
                        + money(paid) + " has been paid.");
            }
        }
        transactions.run(() -> {
            requireStatusChange(reservationId, ReservationStatus.PENDING,
                    ReservationStatus.CONFIRMED);
            audit.record(actor, RESERVATION_CONFIRMED, "RESERVATION", reservationId,
                    "Confirmed after downpayment verification");
            return null;
        });
    }

    /**
     * Cancels a CONFIRMED or PENDING reservation. Payments already taken stay on record; the
     * caller is told the amount paid so a refund can be offered.
     */
    public void cancel(User actor, int reservationId)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.CANCEL_RESERVATION);
        Reservation existing = requireReservation(reservationId);
        if (existing.status() != ReservationStatus.CONFIRMED
                && existing.status() != ReservationStatus.PENDING) {
            throw new BookingException(existing.status() == ReservationStatus.CHECKED_IN
                    ? "An in-house guest cannot be cancelled. Check them out instead."
                    : "Only pending or confirmed reservations can be cancelled.");
        }
        ReservationStatus expected = existing.status();

        BigDecimal paid = payments.sumForReservation(reservationId);
        transactions.run(() -> {
            requireStatusChange(reservationId, expected,
                    ReservationStatus.CANCELLED);
            audit.record(actor, RESERVATION_CANCELLED, "RESERVATION", reservationId,
                    "Cancelled; " + money(paid) + " paid, refund may be due");
            return null;
        });
    }

    /**
     * Checks a guest in. Before the arrival date only a Manager may do it, and they
     * must give a reason, which is audited.
     */
    public void checkIn(User actor, int reservationId, String overrideReason)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.CHECK_IN_OUT);
        Reservation existing = requireReservation(reservationId);
        if (existing.status() != ReservationStatus.CONFIRMED) {
            throw new BookingException("Only confirmed reservations can be checked in.");
        }

        // A guest may not be checked in while money is still owed on the stay, unless
        // the booking is on an installment plan, which is settled over time.
        BigDecimal paid = payments.sumForReservation(reservationId);
        boolean installment = payments.listForReservation(reservationId).stream()
                .anyMatch(payment -> payment.installmentType() == InstallmentType.INSTALLMENT);
        if (!installment && paid.compareTo(existing.total()) < 0) {
            throw new BookingException("This reservation has an unpaid balance of "
                    + money(existing.total().subtract(paid))
                    + ". Settle the balance before check-in.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String override = null;
        if (now.isBefore(existing.checkInAt())) {
            if (actor.role() == Role.FRONT_DESK) {
                throw new BookingException("This guest is not due to arrive until "
                        + describeInstant(existing.checkInAt()) + ".");
            }
            if (overrideReason == null || overrideReason.isBlank()) {
                throw new BookingException(
                        "A reason is required to check in before the scheduled arrival.");
            }
            override = overrideReason.trim();
        }

        String reason = override;
        transactions.run(() -> {
            requireStatusChange(reservationId, ReservationStatus.CONFIRMED,
                    ReservationStatus.CHECKED_IN);
            audit.record(actor, RESERVATION_CHECKED_IN, "RESERVATION", reservationId,
                    reason == null ? "Checked in" : "Checked in early: " + reason);
            return null;
        });
    }

    public void checkOut(User actor, int reservationId)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.CHECK_IN_OUT);
        Reservation existing = requireReservation(reservationId);
        if (existing.status() != ReservationStatus.CHECKED_IN) {
            throw new BookingException("Only checked-in guests can be checked out.");
        }

        transactions.run(() -> {
            requireStatusChange(reservationId, ReservationStatus.CHECKED_IN,
                    ReservationStatus.CHECKED_OUT);
            audit.record(actor, RESERVATION_CHECKED_OUT, "RESERVATION", reservationId, "Checked out");
            return null;
        });
    }

    public Optional<Reservation> find(User actor, int reservationId) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return reservations.findById(reservationId);
    }

    /** Reservations for the table, newest first. Null filters mean "any". */
    public List<ReservationListItem> search(User actor, String text, ReservationStatus status,
                                            LocalDate from, LocalDate to)
            throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return reservations.search(text == null ? "" : text.trim(), status, from, to);
    }

    /** Every booking for one guest, newest first, for the guest screen's history panel. */
    public List<ReservationListItem> history(User actor, int guestId)
            throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return reservations.forGuest(guestId);
    }

    /**
     * Occupying reservations that touch {@code [from, to)}, for the calendar grid. Cancelled
     * and checked-out stays are left out because their rooms are free again.
     */
    public List<ReservationListItem> calendar(User actor, LocalDate from, LocalDate to)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_CALENDAR);
        if (from == null || to == null || !to.isAfter(from)) {
            throw new BookingException("The calendar range needs an end date after the start date.");
        }
        return reservations.search("", null, from, to).stream()
                .filter(item -> item.status() == ReservationStatus.CONFIRMED
                        || item.status() == ReservationStatus.CHECKED_IN)
                .toList();
    }

    /** Arrivals, departures, in-house guests and free rooms for the current day. */
    public TodaySnapshot today(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_TODAY);
        LocalDate today = LocalDate.now(clock);
        LocalDate tomorrow = today.plusDays(1);
        Map<Integer, HousekeepingStatus> readiness = housekeeping.all();
        int availableTonight = (int) rooms.findActive().stream()
                .filter(room -> !reservations.overlaps(room.id(), today, tomorrow, null))
                .filter(room -> !blocks.overlaps(room.id(), today, tomorrow))
                .filter(room -> isBookable(readiness, room.id()))
                .count();
        return new TodaySnapshot(today,
                reservations.arrivalsOn(today),
                reservations.departuresOn(today),
                reservations.inHouse(),
                availableTonight);
    }

    /** Online reservations created after {@code since}, newest first. */
    public List<ReservationListItem> onlineSince(User actor, java.time.LocalDateTime since)
            throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return reservations.onlineSince(since);
    }

    /**
     * Active rooms that are free for the half-open range, excluding the reservation being
     * edited so it does not rule out its own room. Rooms blocked for maintenance are left out.
     */
    public List<Room> availableRooms(User actor, LocalDate checkIn, LocalDate checkOut,
                                     Integer excludeReservationId)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        validateDates(checkIn, checkOut);
        Map<Integer, HousekeepingStatus> readiness = housekeeping.all();
        // The reservation being edited keeps its own room in the list even if housekeeping
        // has not cleared it: the booking is already sold, and dropping the room here would
        // silently move the guest when the dialog saved.
        Integer keepRoomId = excludeReservationId == null ? null
                : reservations.findById(excludeReservationId).map(Reservation::roomId).orElse(null);
        return rooms.findActive().stream()
                .filter(room -> !reservations.overlaps(room.id(), checkIn, checkOut,
                        excludeReservationId))
                .filter(room -> !blocks.overlaps(room.id(), checkIn, checkOut))
                .filter(room -> isBookable(readiness, room.id())
                        || (keepRoomId != null && room.id() == keepRoomId))
                .toList();
    }

    /**
     * Active rooms free for the exact stay instants, used by the booking dialog so a room
     * with a late checkout is not offered to an earlier arrival on the same day.
     */
    public List<Room> availableRooms(User actor, LocalDate checkIn, LocalTime checkInTime,
                                     LocalDate checkOut, LocalTime checkOutTime,
                                     Integer excludeReservationId)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        validateStay(checkIn, checkInTime, checkOut, checkOutTime);
        Map<Integer, HousekeepingStatus> readiness = housekeeping.all();
        Integer keepRoomId = excludeReservationId == null ? null
                : reservations.findById(excludeReservationId).map(Reservation::roomId).orElse(null);
        LocalDateTime checkInAt = checkIn.atTime(checkInTime);
        LocalDateTime checkOutAt = checkOut.atTime(checkOutTime);
        return rooms.findActive().stream()
                .filter(room -> !reservations.overlapsAt(room.id(), checkInAt, checkOutAt,
                        excludeReservationId))
                .filter(room -> !blocks.overlaps(room.id(), checkIn, checkOut))
                .filter(room -> isBookable(readiness, room.id())
                        || (keepRoomId != null && room.id() == keepRoomId))
                .toList();
    }

    /**
     * Prices a prospective stay so the dialog can show the summary while the user types.
     * Applies the same rate rules, charges and discount rules as saving.
     */
    public ReservationQuote quote(User actor, int roomId, LocalDate checkIn, LocalDate checkOut,
                                  BigDecimal discountPercent)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        Room room = requireBookableRoom(roomId);
        validateDates(checkIn, checkOut);
        BigDecimal discount = resolveDiscount(actor, discountPercent);
        Charges charges = price(room, checkIn, checkOut, discount);
        long nights = java.time.temporal.ChronoUnit.DAYS.between(checkIn, checkOut);
        BigDecimal discounted = applyDiscount(charges.subtotal(), discount);
        return new ReservationQuote(nights, charges.subtotal(), charges.seasonalAdjustment(),
                discount, charges.subtotal().subtract(discounted), charges.serviceCharge(),
                charges.tax(), charges.total());
    }

    private Reservation shortenStay(User actor, Reservation existing, int roomId,
                                    LocalDate checkIn, LocalTime checkInTime,
                                    LocalDate checkOut, LocalTime checkOutTime)
            throws AccessDeniedException, BookingException {
        if (actor.role() == Role.FRONT_DESK) {
            throw new AccessDeniedException(
                    "Only a Manager can change the dates of an in-house stay.");
        }
        if (roomId != existing.roomId()) {
            throw new BookingException("An in-house guest cannot be moved to another room here.");
        }
        if (checkIn == null || checkOut == null || checkInTime == null || checkOutTime == null) {
            throw new BookingException("Choose check-in and check-out dates and times.");
        }
        LocalDateTime newIn = checkIn.atTime(checkInTime);
        LocalDateTime newOut = checkOut.atTime(checkOutTime);
        if (newIn.isBefore(existing.checkInAt()) || newOut.isAfter(existing.checkOutAt())) {
            throw new BookingException(
                    "An in-house stay can only be shortened, not extended or moved earlier.");
        }
        if (!newOut.isAfter(newIn)) {
            throw new BookingException("Check-out must be after check-in.");
        }

        long oldNights = existing.nights();
        long newNights = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (newNights < 1) {
            throw new BookingException("A stay must include at least one night.");
        }
        boolean laterStart = newIn.isAfter(existing.checkInAt());
        boolean earlierEnd = newOut.isBefore(existing.checkOutAt());
        if (!laterStart && !earlierEnd) {
            throw new BookingException("An in-house stay can only be shortened.");
        }

        // Keep the nightly rate the guest was booked at, then re-apply the charges.
        BigDecimal nightlyRate = existing.subtotal()
                .divide(BigDecimal.valueOf(oldNights), 2, RoundingMode.HALF_UP);
        BigDecimal subtotal = nightlyRate.multiply(BigDecimal.valueOf(newNights))
                .setScale(2, RoundingMode.HALF_UP);
        Charges charges = chargesFor(subtotal, existing.discountPercent(), BigDecimal.ZERO);

        Reservation shortened = new Reservation(existing.id(), existing.guestId(), existing.roomId(),
                checkIn, checkOut, checkInTime, checkOutTime, existing.numGuests(),
                subtotal, existing.discountPercent(),
                charges.serviceCharge(), charges.tax(), charges.total(),
                ReservationStatus.CHECKED_IN, existing.notes(), existing.packages(), existing.createdBy(),
                existing.createdAt());

        transactions.run(() -> {
            reservations.update(shortened);
            audit.record(actor, RESERVATION_EDITED, "RESERVATION", existing.id(),
                    "Early departure: shortened to " + describeInstant(newIn) + " to "
                            + describeInstant(newOut));
            return null;
        });
        return shortened;
    }

    private void writeDeposit(User actor, int reservationId, InitialDeposit deposit) {
        BigDecimal amount = deposit.amount().setScale(2, RoundingMode.HALF_UP);
        InstallmentType installmentType = deposit.installmentType();
        Integer installmentMonths = deposit.installmentMonths();
        java.time.LocalDate nextDueDate = null;
        if (installmentType == InstallmentType.INSTALLMENT && installmentMonths != null
                && installmentMonths > 0) {
            nextDueDate = java.time.LocalDate.now().plusMonths(1);
        }
        payments.insert(reservationId, amount, deposit.method(), trim(deposit.reference()),
                "Initial deposit", actor.id(), installmentType, installmentMonths, nextDueDate);
        audit.record(actor, PAYMENT_RECORDED, "RESERVATION", reservationId,
                "Initial deposit " + money(amount));
    }

    private void requireStatusChange(int reservationId, ReservationStatus expected,
                                     ReservationStatus next) throws BookingException {
        if (reservations.updateStatus(reservationId, expected, next) == 0) {
            throw new BookingException(
                    "This reservation was changed by someone else. Refresh and try again.");
        }
    }

    private Room requireBookableRoom(int roomId) throws BookingException {
        Room room = rooms.findById(roomId)
                .orElseThrow(() -> new BookingException("That room no longer exists."));
        if (!room.active()) {
            throw new BookingException(room.name() + " is not available for booking.");
        }
        return room;
    }

    /**
     * Only a room housekeeping has cleared may be sold. A dirty room is still occupied by
     * yesterday's stay until it is cleaned, and an out-of-order room cannot host anyone.
     */
    private static boolean isBookable(Map<Integer, HousekeepingStatus> readiness, int roomId) {
        HousekeepingStatus status = readiness.getOrDefault(roomId, HousekeepingStatus.CLEAN);
        return status == HousekeepingStatus.CLEAN || status == HousekeepingStatus.INSPECTED;
    }

    private void requireHousekeepingReady(Room room) throws BookingException {
        HousekeepingStatus status = housekeeping.all()
                .getOrDefault(room.id(), HousekeepingStatus.CLEAN);
        if (status == HousekeepingStatus.OUT_OF_ORDER) {
            throw new BookingException(room.name() + " is out of order and cannot be booked.");
        }
        if (status == HousekeepingStatus.DIRTY) {
            throw new BookingException(room.name()
                    + " still needs cleaning. Mark it clean or inspected before booking it.");
        }
    }

    private Guest requireGuest(int guestId) throws BookingException {
        return guests.findById(guestId)
                .orElseThrow(() -> new BookingException("That guest no longer exists."));
    }

    private Reservation requireReservation(int id) throws BookingException {
        return reservations.findById(id)
                .orElseThrow(() -> new BookingException("That reservation no longer exists."));
    }

    private void requireNotBlocked(Room room, LocalDate checkIn, LocalDate checkOut)
            throws BookingException {
        if (blocks.overlaps(room.id(), checkIn, checkOut)) {
            throw new BookingException(room.name()
                    + " is out of service for maintenance on some of those dates.");
        }
    }

    private void validateDates(LocalDate checkIn, LocalDate checkOut) throws BookingException {
        if (checkIn == null || checkOut == null) {
            throw new BookingException("Choose a check-in and check-out date.");
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new BookingException("Check-out must be after check-in.");
        }
        if (checkIn.isBefore(LocalDate.now(clock))) {
            throw new BookingException("Check-in cannot be in the past.");
        }
    }

    /** Dates and times together: a stay still needs at least one whole night. */
    private void validateStay(LocalDate checkIn, LocalTime checkInTime,
                              LocalDate checkOut, LocalTime checkOutTime)
            throws BookingException {
        validateDates(checkIn, checkOut);
        if (checkInTime == null || checkOutTime == null) {
            throw new BookingException("Choose a check-in and check-out time.");
        }
        if (!checkOut.atTime(checkOutTime).isAfter(checkIn.atTime(checkInTime))) {
            throw new BookingException("Check-out must be after check-in.");
        }
    }

    /** The standard arrival time for a new booking, editable in Settings. */
    public LocalTime defaultCheckInTime() {
        return settings.checkInTime();
    }

    /** The standard departure time for a new booking, editable in Settings. */
    public LocalTime defaultCheckOutTime() {
        return settings.checkOutTime();
    }

    private static void validateGuests(int numGuests, Room room) throws BookingException {
        if (numGuests < 1) {
            throw new BookingException("At least one guest is required.");
        }
        if (numGuests > room.capacity()) {
            throw new BookingException(room.name() + " sleeps at most " + room.capacity() + " guests.");
        }
    }

    private void requireValidDeposit(InitialDeposit deposit) throws BookingException {
        if (deposit == null) {
            return;
        }
        if (deposit.amount() == null || deposit.amount().signum() <= 0) {
            throw new BookingException("A deposit must be greater than zero.");
        }
        if (deposit.method() == null) {
            throw new BookingException("Choose how the deposit was paid.");
        }
    }

    private BigDecimal resolveDiscount(User actor, BigDecimal requested)
            throws AccessDeniedException, BookingException {
        BigDecimal discount = requested == null ? BigDecimal.ZERO : requested;
        if (discount.signum() < 0 || discount.compareTo(HUNDRED) > 0) {
            throw new BookingException("The discount must be between 0 and 100 percent.");
        }
        discount = discount.setScale(2, RoundingMode.HALF_UP);
        if (discount.signum() == 0 || actor.role().has(Permission.DISCOUNT_ANY)) {
            return discount;
        }

        Authz.require(actor, Permission.DISCOUNT_LIMITED);
        int limit = settings.frontDeskMaxDiscountPercent();
        if (discount.compareTo(BigDecimal.valueOf(limit)) > 0) {
            throw new AccessDeniedException("A discount above " + limit
                    + "% must be applied by a Manager.");
        }
        return discount;
    }

    /**
     * Prices every night separately so a seasonal rule can cover only part of a stay,
     * then applies the discount, the service charge and the tax in that order.
     */
    private Charges price(Room room, LocalDate checkIn, LocalDate checkOut, BigDecimal discount) {
        List<RateRule> rules = rateRules.activeForRange(room.id(), checkIn, checkOut);
        BigDecimal baseSubtotal = BigDecimal.ZERO;
        BigDecimal subtotal = BigDecimal.ZERO;
        for (LocalDate night = checkIn; night.isBefore(checkOut); night = night.plusDays(1)) {
            RateRule rule = bestRule(rules, night, room.id());
            BigDecimal rate = room.ratePerNight();
            if (rule != null) {
                rate = rate.multiply(HUNDRED.add(rule.adjustmentPercent()))
                        .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            }
            subtotal = subtotal.add(rate);
            baseSubtotal = baseSubtotal.add(room.ratePerNight());
        }
        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        baseSubtotal = baseSubtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal seasonalAdjustment = subtotal.subtract(baseSubtotal);
        return chargesFor(subtotal, discount, seasonalAdjustment);
    }

    private Charges chargesFor(BigDecimal subtotal, BigDecimal discount, BigDecimal seasonalAdjustment) {
        BigDecimal discounted = applyDiscount(subtotal, discount);
        BigDecimal serviceCharge = discounted.multiply(settings.serviceChargePercent())
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal tax = discounted.add(serviceCharge).multiply(settings.taxPercent())
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal total = discounted.add(serviceCharge).add(tax)
                .setScale(2, RoundingMode.HALF_UP);
        return new Charges(subtotal, serviceCharge, tax, total, seasonalAdjustment);
    }

    /**
     * The most specific rule covering a night: the room's own rule beats an all-rooms rule,
     * then the latest start date, then the newest row. Sorting here rather than trusting the
     * repository keeps the price the same however the rows came back.
     */
    private static RateRule bestRule(List<RateRule> rules, LocalDate night, int roomId) {
        return rules.stream()
                .filter(rule -> rule.appliesTo(roomId))
                .filter(rule -> !night.isBefore(rule.startDate()) && night.isBefore(rule.endDate()))
                .min(Comparator
                        .comparing((RateRule rule) -> rule.roomId() == null ? 1 : 0)
                        .thenComparing(RateRule::startDate, Comparator.reverseOrder())
                        .thenComparing(rule -> -rule.id()))
                .orElse(null);
    }

    private static BigDecimal applyDiscount(BigDecimal subtotal, BigDecimal discountPercent) {
        return subtotal.multiply(HUNDRED.subtract(discountPercent))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private static BookingException conflict(Room room) {
        return new BookingException(room.name() + " is already booked for some of those dates.");
    }

    private static String describe(String roomName, LocalDateTime checkIn, LocalDateTime checkOut,
                                   BigDecimal discount) {
        String base = roomName + ", " + describeInstant(checkIn) + " to " + describeInstant(checkOut);
        return discount.signum() > 0 ? base + ", discount " + discount.stripTrailingZeros()
                .toPlainString() + "%" : base;
    }

    private static String describeInstant(LocalDateTime instant) {
        return instant.toLocalDate() + " " + instant.toLocalTime();
    }

    private static String money(BigDecimal amount) {
        return "PHP " + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String trim(String value) {
        if (value == null) {
            return null;
        }
        String clean = value.trim();
        return clean.isEmpty() ? null : clean;
    }

    private static String validateNotes(String notes) throws BookingException {
        String clean = trim(notes);
        if (clean != null && clean.length() > 500) {
            throw new BookingException("Notes must be at most 500 characters.");
        }
        return clean;
    }

    private static String validatePackages(String packages) throws BookingException {
        String clean = trim(packages);
        if (clean != null && clean.length() > 500) {
            throw new BookingException("Packages must be at most 500 characters.");
        }
        return clean;
    }

    /** Priced values for one stay. {@code total} includes service charge and tax. */
    private record Charges(BigDecimal subtotal, BigDecimal serviceCharge, BigDecimal tax,
                           BigDecimal total, BigDecimal seasonalAdjustment) {
    }
}
