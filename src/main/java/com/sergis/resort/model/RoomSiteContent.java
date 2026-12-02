package com.sergis.resort.model;

/**
 * The marketing copy the public website shows for one room. Kept apart from {@link Room}
 * so changing a photo or a tagline never touches booking logic or stored reservation rates.
 *
 * @param imagePath a path relative to the portal's public folder, e.g. {@code uploads/room-1.jpg},
 *                  or null when the site should show its placeholder
 */
public record RoomSiteContent(
        int roomId,
        String displayTag,
        String beds,
        String highlights,
        String amenities,
        String imagePath,
        int sortOrder) {

    /** A blank listing for a room that has never been edited on the website screen. */
    public static RoomSiteContent empty(int roomId) {
        return new RoomSiteContent(roomId, null, null, null, null, null, 0);
    }
}
