package com.sergis.resort.service;

import java.math.BigDecimal;

/** A priced stay preview for the reservation dialog. Computed by the service, never the UI. */
public record ReservationQuote(
        long nights,
        BigDecimal subtotal,
        BigDecimal seasonalAdjustment,
        BigDecimal discountPercent,
        BigDecimal discountAmount,
        BigDecimal serviceCharge,
        BigDecimal taxAmount,
        BigDecimal total) {
}
