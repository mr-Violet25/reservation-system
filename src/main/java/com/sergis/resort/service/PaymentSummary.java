package com.sergis.resort.service;

import com.sergis.resort.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * The money position of one reservation, derived on read: the stored total, everything
 * paid or refunded, the remaining balance and the resulting status.
 */
public record PaymentSummary(
        BigDecimal total,
        BigDecimal paid,
        BigDecimal balance,
        PaymentStatus status) {
}
