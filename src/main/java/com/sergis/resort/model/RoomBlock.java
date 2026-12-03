package com.sergis.resort.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A room taken out of service for a range of dates (repair, repainting, pest control).
 *
 * <p>The range is half-open like a stay: a block ending on the 5th lets a guest arrive on
 * the 5th. A block is not a reservation — it has no guest, no money and no payment.
 */
public record RoomBlock(
        int id,
        int roomId,
        String roomName,
        LocalDate startDate,
        LocalDate endDate,
        String reason,
        String createdBy,
        LocalDateTime createdAt) {

    public boolean overlaps(LocalDate from, LocalDate to) {
        return startDate.isBefore(to) && from.isBefore(endDate);
    }
}
