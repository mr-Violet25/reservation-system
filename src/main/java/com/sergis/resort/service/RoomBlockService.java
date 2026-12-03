package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.RoomBlock;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * Takes a room out of service for specific dates instead of deactivating it forever.
 *
 * <p>A block may not overlap a guest's stay: the desk should move or cancel that booking
 * first, so nobody arrives to a room under repair. Blocks never touch availability of other
 * rooms and never appear in revenue figures.
 */
public final class RoomBlockService {

    public static final String ROOM_BLOCKED = "ROOM_BLOCKED";
    public static final String ROOM_UNBLOCKED = "ROOM_UNBLOCKED";

    private final RoomBlockRepository blocks;
    private final RoomRepository rooms;
    private final ReservationRepository reservations;
    private final AuditService audit;
    private final Clock clock;

    public RoomBlockService(RoomBlockRepository blocks, RoomRepository rooms,
                            ReservationRepository reservations, AuditService audit, Clock clock) {
        this.blocks = Objects.requireNonNull(blocks, "blocks");
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.reservations = Objects.requireNonNull(reservations, "reservations");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public List<RoomBlock> upcoming(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        return blocks.upcoming(LocalDate.now(clock));
    }

    public RoomBlock create(User actor, int roomId, LocalDate from, LocalDate to, String reason)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        Room room = rooms.findById(roomId)
                .orElseThrow(() -> new BookingException("That room no longer exists."));
        if (from == null || to == null) {
            throw new BookingException("Choose the first and last day the room is unavailable.");
        }
        if (!to.isAfter(from)) {
            throw new BookingException("The block must end after it starts.");
        }
        if (to.isBefore(LocalDate.now(clock))) {
            throw new BookingException("That block is entirely in the past.");
        }
        String cleanReason = reason == null ? "" : reason.trim();
        if (cleanReason.isEmpty()) {
            throw new BookingException("Give a short reason so the next shift knows why.");
        }
        if (cleanReason.length() > 120) {
            throw new BookingException("The reason must be at most 120 characters.");
        }
        if (reservations.overlaps(roomId, from, to, null)) {
            throw new BookingException(room.name()
                    + " has a guest booked during those dates. Move or cancel it first.");
        }
        if (blocks.overlaps(roomId, from, to)) {
            throw new BookingException(room.name() + " is already blocked for some of those dates.");
        }

        int id = blocks.insert(roomId, from, to, cleanReason, actor.id());
        long days = ChronoUnit.DAYS.between(from, to);
        audit.record(actor, ROOM_BLOCKED, "ROOM", roomId,
                room.name() + ", " + from + " to " + to + " (" + days + " nights): " + cleanReason);
        return blocks.upcoming(from).stream()
                .filter(block -> block.id() == id)
                .findFirst()
                .orElseThrow(() -> new BookingException("The block could not be read back."));
    }

    public void remove(User actor, int blockId) throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_ROOMS);
        RoomBlock block = blocks.upcoming(LocalDate.now(clock)).stream()
                .filter(candidate -> candidate.id() == blockId)
                .findFirst()
                .orElseThrow(() -> new BookingException("That block no longer exists."));
        blocks.delete(blockId);
        audit.record(actor, ROOM_UNBLOCKED, "ROOM", block.roomId(),
                block.roomName() + ", " + block.startDate() + " to " + block.endDate());
    }
}
