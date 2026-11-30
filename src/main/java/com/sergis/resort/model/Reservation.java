package com.sergis.resort.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * A stay for one guest in one room.
 *
 * <p>{@code subtotal} is the room rate at booking time multiplied by the nights, so later
 * rate changes never alter an existing booking. {@code total} is that subtotal after the
 * manual discount percentage.
 */
public record Reservation(
        int id,
        int guestId,
        int roomId,
        LocalDate checkIn,
        LocalDate checkOut,
        int numGuests,
        BigDecimal subtotal,
        BigDecimal discountPercent,
        BigDecimal total,
        ReservationStatus status,
        String notes,
        int createdBy,
        LocalDateTime createdAt) {

    public long nights() {
        return ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    public DateRange dateRange() {
        return new DateRange(checkIn, checkOut);
    }
}
