package com.sergis.resort.service;

import com.sergis.resort.model.PaymentStatus;
import com.sergis.resort.model.ReservationStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * One row of the reservations table: the stay, its guest and room names, the money and when
 * the booking was made.
 */
public record ReservationListItem(
        int id,
        String guestName,
        String roomName,
        LocalDate checkIn,
        LocalDate checkOut,
        LocalTime checkInTime,
        LocalTime checkOutTime,
        int numGuests,
        BigDecimal subtotal,
        BigDecimal serviceCharge,
        BigDecimal taxAmount,
        BigDecimal total,
        BigDecimal paid,
        ReservationStatus status,
        String bookingSource,
        LocalDateTime createdAt,
        String bookingReference,
        boolean installment) {

    public long nights() {
        return ChronoUnit.DAYS.between(checkIn, checkOut);
    }

    public LocalDateTime checkInAt() {
        return checkIn.atTime(checkInTime);
    }

    public LocalDateTime checkOutAt() {
        return checkOut.atTime(checkOutTime);
    }

    public BigDecimal balance() {
        return total.subtract(paid);
    }

    public PaymentStatus paymentStatus() {
        return PaymentStatus.of(total, paid);
    }

    /** Room total after the discount, before service charge and tax. */
    public BigDecimal roomTotal() {
        return total.subtract(serviceCharge == null ? BigDecimal.ZERO : serviceCharge)
                .subtract(taxAmount == null ? BigDecimal.ZERO : taxAmount);
    }
}
