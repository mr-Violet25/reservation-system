package com.sergis.resort.service;

import com.sergis.resort.model.PaymentMethod;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Cashier reconciliation for a day: what came in, what was refunded, and the net per
 * payment method. Counter cash (the CASH row) is what should be in the drawer.
 */
public record CashReport(
        BigDecimal gross,
        BigDecimal refunds,
        BigDecimal net,
        Map<PaymentMethod, BigDecimal> netByMethod,
        Map<PaymentMethod, BigDecimal> grossByMethod,
        int paymentCount) {
}
