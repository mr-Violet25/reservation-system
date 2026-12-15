package com.sergis.resort.service;

import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.Payment;
import com.sergis.resort.model.PaymentMethod;

import java.math.BigDecimal;
import java.util.List;

/** Append-only persistence for payments. A negative amount is a refund. */
public interface PaymentRepository {

    int insert(int reservationId, BigDecimal amount, PaymentMethod method,
               String reference, String note, int receivedBy);

    /** Same as {@link #insert} but records which installment the payment covers. */
    int insert(int reservationId, BigDecimal amount, PaymentMethod method,
               String reference, String note, int receivedBy, InstallmentType installmentType);

    /** Same as {@link #insert} but also records installment months and the next due date. */
    int insert(int reservationId, BigDecimal amount, PaymentMethod method,
               String reference, String note, int receivedBy, InstallmentType installmentType,
               Integer installmentMonths, java.time.LocalDate nextDueDate);

    List<Payment> listForReservation(int reservationId);

    /** Installment payments whose next due date is on or before the given date. */
    List<Payment> listDueInstallments(java.time.LocalDate asOf);

    /** Sum of all payments and refunds for the reservation; 0 when there are none. */
    BigDecimal sumForReservation(int reservationId);

    /**
     * True when a payment with this method and reference is already recorded anywhere.
     * A transfer reference identifies one payment, so it may not be posted twice.
     */
    boolean existsByReference(PaymentMethod method, String reference);
}
