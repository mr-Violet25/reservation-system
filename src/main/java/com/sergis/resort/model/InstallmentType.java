package com.sergis.resort.model;

/**
 * The role a payment plays in settling a reservation. Used by the installment tracker
 * to show which part of the balance has been covered (down payment, mid-term
 * installment, final settlement).
 */
public enum InstallmentType {
    DOWN_PAYMENT,
    INSTALLMENT,
    FINAL_SETTLEMENT,
    OTHER
}