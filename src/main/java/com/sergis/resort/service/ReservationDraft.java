package com.sergis.resort.service;

import java.math.BigDecimal;
import java.time.LocalDate;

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
        int numGuests,
        BigDecimal subtotal,
        BigDecimal discountPercent,
        BigDecimal serviceCharge,
        BigDecimal taxAmount,
        BigDecimal total,
        String notes,
        int createdBy) {
}
