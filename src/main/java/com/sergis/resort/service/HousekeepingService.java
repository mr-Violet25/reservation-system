package com.sergis.resort.service;

import com.sergis.resort.model.HousekeepingStatus;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.Room;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Room readiness for the front desk: clean, inspected, dirty, or out of order.
 *
 * <p>This is deliberately separate from a maintenance block. Housekeeping is "right now";
 * a block is "these dates are not sellable". Any user who can see rooms may update it,
 * because the desk and the cleaners are the people who know.
 */
public final class HousekeepingService {

    public static final String HOUSEKEEPING_UPDATED = "HOUSEKEEPING_UPDATED";

    private final HousekeepingRepository housekeeping;
    private final RoomRepository rooms;
    private final AuditService audit;

    public HousekeepingService(HousekeepingRepository housekeeping, RoomRepository rooms,
                               AuditService audit) {
        this.housekeeping = Objects.requireNonNull(housekeeping, "housekeeping");
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    /** One row per active room, in the order the desk meets them. */
    public List<RoomReadiness> list(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        Map<Integer, HousekeepingStatus> statuses = housekeeping.all();
        List<RoomReadiness> result = new ArrayList<>();
        for (Room room : rooms.findActive()) {
            result.add(new RoomReadiness(room.id(), room.name(), room.type(),
                    statuses.getOrDefault(room.id(), HousekeepingStatus.CLEAN)));
        }
        return result;
    }

    public void setStatus(User actor, int roomId, HousekeepingStatus status)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_ROOMS);
        if (status == null) {
            throw new BookingException("Choose a room status.");
        }
        Room room = rooms.findById(roomId)
                .orElseThrow(() -> new BookingException("That room no longer exists."));
        housekeeping.set(roomId, status, actor.id());
        audit.record(actor, HOUSEKEEPING_UPDATED, "ROOM", roomId,
                room.name() + ": " + status.label());
    }

    /** A room plus its current readiness, for the housekeeping dialog. */
    public record RoomReadiness(int roomId, String roomName, String roomType,
                                HousekeepingStatus status) {
    }
}
