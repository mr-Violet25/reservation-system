package com.sergis.resort.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * The fully priced values a new reservation is stored with. Built by
 * {@link ReservationService} after validating the request, so a repository never has to
 * decide prices or rules.
 */
public record ReservationDraft(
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
        String notes,
        String packages,
        int createdBy) {
}
