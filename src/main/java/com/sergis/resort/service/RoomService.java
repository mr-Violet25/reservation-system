package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.RateRule;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.math.BigDecimal;
import java.math.RoundingMode;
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
    public static final String RATE_RULE_CREATED = "RATE_RULE_CREATED";
    public static final String RATE_RULE_DELETED = "RATE_RULE_DELETED";

    private final RoomRepository rooms;
    private final ReservationRepository reservations;
    private final RateRuleRepository rateRules;
    private final AuditService audit;
    private final Clock clock;

    public RoomService(RoomRepository rooms, ReservationRepository reservations,
                       RateRuleRepository rateRules, AuditService audit, Clock clock) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.rateRules = Objects.requireNonNull(rateRules, "rateRules");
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

    /** Every seasonal rule, active or not, newest first. */
    public List<RateRule> rateRules(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        return rateRules.all();
    }

    /**
     * Adds a seasonal, holiday or promotional adjustment. A null {@code roomId} covers every
     * room. The rule only prices new bookings; existing stays keep what they were sold at.
     */
    public RateRule createRateRule(User actor, String name, Integer roomId, LocalDate from,
                                   LocalDate to, BigDecimal adjustmentPercent)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        String cleanName = requireText(name, "Rule name", 60);
        if (from == null || to == null) {
            throw new BookingException("Choose the first and last day of the rule.");
        }
        if (!to.isAfter(from)) {
            throw new BookingException("The rule must end after it starts.");
        }
        if (to.isBefore(LocalDate.now(clock))) {
            throw new BookingException("That rule is entirely in the past.");
        }
        if (adjustmentPercent == null) {
            throw new BookingException("Enter the percentage adjustment.");
        }
        if (adjustmentPercent.compareTo(BigDecimal.valueOf(-100)) < 0
                || adjustmentPercent.compareTo(BigDecimal.valueOf(300)) > 0) {
            throw new BookingException("The adjustment must be between -100% and 300%.");
        }
        BigDecimal adjustment = adjustmentPercent.setScale(2, RoundingMode.HALF_UP);
        if (roomId != null) {
            requireRoom(roomId);
        }

        int id = rateRules.insert(cleanName, roomId, from, to, adjustment);
        String scope = roomId == null ? "all rooms" : requireRoom(roomId).name();
        audit.record(actor, RATE_RULE_CREATED, "ROOM", roomId,
                cleanName + ", " + scope + ", " + from + " to " + to + ", "
                        + adjustment.stripTrailingZeros().toPlainString() + "%");
        return rateRules.all().stream()
                .filter(rule -> rule.id() == id)
                .findFirst()
                .orElseThrow(() -> new BookingException("The rate rule could not be read back."));
    }

    public void deleteRateRule(User actor, int ruleId) throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        RateRule rule = rateRules.all().stream()
                .filter(candidate -> candidate.id() == ruleId)
                .findFirst()
                .orElseThrow(() -> new BookingException("That rate rule no longer exists."));
        rateRules.delete(ruleId);
        audit.record(actor, RATE_RULE_DELETED, "ROOM", rule.roomId(),
                rule.name() + ", " + rule.startDate() + " to " + rule.endDate());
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
