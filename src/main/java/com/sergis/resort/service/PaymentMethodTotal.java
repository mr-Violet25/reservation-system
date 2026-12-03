package com.sergis.resort.service;

import com.sergis.resort.model.PaymentMethod;

import java.math.BigDecimal;

/** Money taken and refunded through one payment method in a period. */
public record PaymentMethodTotal(
        PaymentMethod method,
        BigDecimal gross,
        BigDecimal refunds,
        BigDecimal net,
        int count) {
}
