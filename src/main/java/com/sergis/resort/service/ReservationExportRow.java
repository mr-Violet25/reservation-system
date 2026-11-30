package com.sergis.resort.service;

import com.sergis.resort.model.ReservationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

/** A reservation flattened with its guest and room names, for CSV export and reports. */
public record ReservationExportRow(
        int id,
        String guestName,
        String roomName,
        LocalDate checkIn,
        LocalDate checkOut,
        int numGuests,
        BigDecimal subtotal,
        BigDecimal discountPercent,
        BigDecimal total,
        ReservationStatus status) {
}
