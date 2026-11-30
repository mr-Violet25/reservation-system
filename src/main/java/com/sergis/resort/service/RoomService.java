package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Room administration. Rate changes apply to new bookings only, because a reservation stores
 * the price it was booked at. A room with upcoming blocking stays cannot be deactivated.
 */
public final class RoomService {

    public static final String ROOM_CREATED = "ROOM_CREATED";
    public static final String ROOM_UPDATED = "ROOM_UPDATED";
    public static final String ROOM_ACTIVATED = "ROOM_ACTIVATED";
    public static final String ROOM_DEACTIVATED = "ROOM_DEACTIVATED";

    private final RoomRepository rooms;
    private final ReservationRepository reservations;
    private final AuditService audit;
    private final Clock clock;

    public RoomService(RoomRepository rooms, ReservationRepository reservations,
                       AuditService audit, Clock clock) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public List<Room> list(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        return rooms.findAll();
    }

    public List<Room> listActive(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        return rooms.findActive();
    }

    public Room create(User actor, String name, String type, int capacity, BigDecimal ratePerNight)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        String cleanName = requireText(name, "Room name", 50);
        String cleanType = requireText(type, "Room type", 40);
        validateCapacity(capacity);
        validateRate(ratePerNight);
        if (rooms.nameTaken(cleanName, null)) {
            throw new BookingException("A room named " + cleanName + " already exists.");
        }

        int id = rooms.insert(cleanName, cleanType, capacity, ratePerNight);
        audit.record(actor, ROOM_CREATED, "ROOM", id, cleanName + " (" + cleanType + ")");
        return rooms.findById(id)
                .orElseThrow(() -> new IllegalStateException("The new room could not be read back"));
    }

    public void update(User actor, int roomId, String name, String type, int capacity,
                       BigDecimal ratePerNight) throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        Room existing = requireRoom(roomId);
        String cleanName = requireText(name, "Room name", 50);
        String cleanType = requireText(type, "Room type", 40);
        validateCapacity(capacity);
        validateRate(ratePerNight);
        if (rooms.nameTaken(cleanName, roomId)) {
            throw new BookingException("A room named " + cleanName + " already exists.");
        }

        rooms.update(roomId, cleanName, cleanType, capacity, ratePerNight);
        String details = cleanName + " (" + cleanType + ")";
        if (ratePerNight.compareTo(existing.ratePerNight()) != 0) {
            details += ", rate " + money(existing.ratePerNight()) + " -> " + money(ratePerNight);
        }
        audit.record(actor, ROOM_UPDATED, "ROOM", roomId, details);
    }

    /** Deactivation is refused while the room still has upcoming blocking stays. */
    public void setActive(User actor, int roomId, boolean active)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        Room room = requireRoom(roomId);
        if (room.active() == active) {
            throw new BookingException("That room is already " + (active ? "active." : "inactive."));
        }
        if (!active && reservations.hasBlockingReservationsFrom(roomId, LocalDate.now(clock))) {
            throw new BookingException(room.name()
                    + " still has upcoming reservations; cancel or move them first.");
        }

        rooms.setActive(roomId, active);
        audit.record(actor, active ? ROOM_ACTIVATED : ROOM_DEACTIVATED, "ROOM", roomId, room.name());
    }

    private Room requireRoom(int roomId) throws BookingException {
        return rooms.findById(roomId)
                .orElseThrow(() -> new BookingException("That room no longer exists."));
    }

    private static String money(BigDecimal amount) {
        return amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private static void validateCapacity(int capacity) throws BookingException {
        if (capacity < 1) {
            throw new BookingException("Capacity must be at least 1.");
        }
    }

    private static void validateRate(BigDecimal ratePerNight) throws BookingException {
        if (ratePerNight == null || ratePerNight.signum() < 0) {
            throw new BookingException("The nightly rate cannot be negative.");
        }
    }

    private static String requireText(String value, String label, int maxLength)
            throws BookingException {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty()) {
            throw new BookingException(label + " is required.");
        }
        if (clean.length() > maxLength) {
            throw new BookingException(label + " must be at most " + maxLength + " characters.");
        }
        return clean;
    }
}
