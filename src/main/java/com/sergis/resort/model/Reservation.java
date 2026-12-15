package com.sergis.resort.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * A stay for one guest in one room.
 *
 * <p>{@code subtotal} is the nightly rates at booking time summed over the nights, so later
 * rate changes never alter an existing booking. {@code total} is that subtotal after the
 * manual discount, plus any service charge and tax.
 */
public record Reservation(
        int id,
        int guestId,
        int roomId,
        LocalDate checkIn,
        LocalDate checkOut,
        LocalTime checkInTime,
        LocalTime checkOutTime,
        int numGuests,
        BigDecimal subtotal,
        BigDecimal discountPercent,
        BigDecimal serviceCharge,
        BigDecimal taxAmount,
        BigDecimal total,
        ReservationStatus status,
        String notes,
        String packages,
        int createdBy,
        LocalDateTime createdAt) {

    public long nights() {
        return ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    public DateRange dateRange() {
        return new DateRange(checkIn, checkOut);
    }

    /** The exact moment the room is promised, not just the day. */
    public LocalDateTime checkInAt() {
        return checkIn.atTime(checkInTime);
    }

    public LocalDateTime checkOutAt() {
        return checkOut.atTime(checkOutTime);
    }

    /** The room total after the discount, before service charge and tax. */
    public BigDecimal discountedRoomTotal() {
        return total.subtract(serviceCharge).subtract(taxAmount);
    }
}
