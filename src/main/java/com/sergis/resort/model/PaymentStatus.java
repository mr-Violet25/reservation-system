package com.sergis.resort.model;

import java.math.BigDecimal;

/**
 * Whether a reservation is paid up. Derived from the total and the sum of payments
 * every time it is read; never stored.
 */
public enum PaymentStatus {

    UNPAID,
    PARTIAL,
    PAID;

    /**
     * @param total the reservation total, already discounted
     * @param paid  the sum of all payments, refunds included as negatives
     */
    public static PaymentStatus of(BigDecimal total, BigDecimal paid) {
        BigDecimal amountPaid = paid == null ? BigDecimal.ZERO : paid;
        if (amountPaid.signum() <= 0) {
            return UNPAID;
        }
        if (amountPaid.compareTo(total) >= 0) {
            return PAID;
        }
        return PARTIAL;
    }
}
