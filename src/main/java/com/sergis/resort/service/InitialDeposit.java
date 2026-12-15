package com.sergis.resort.service;

import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.PaymentMethod;

import java.math.BigDecimal;

/**
 * An optional deposit taken while the booking is created. It is written in the same
 * transaction as the reservation, so a booking can never exist without the deposit the
 * guest paid.
 */
public record InitialDeposit(BigDecimal amount, PaymentMethod method, String reference,
                             InstallmentType installmentType, Integer installmentMonths) {

    /** Backwards-compatible constructor for deposits without an installment label. */
    public InitialDeposit(BigDecimal amount, PaymentMethod method, String reference) {
        this(amount, method, reference, null, null);
    }
}