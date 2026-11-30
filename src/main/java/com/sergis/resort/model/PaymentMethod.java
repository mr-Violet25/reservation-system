package com.sergis.resort.model;

/** How a payment or refund reached the resort. Matches the {@code method} column. */
public enum PaymentMethod {
    CASH,
    GCASH,
    MAYA,
    BANK_TRANSFER,
    CARD,
    OTHER
}
