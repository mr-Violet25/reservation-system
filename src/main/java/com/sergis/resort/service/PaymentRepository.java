package com.sergis.resort.service;

import com.sergis.resort.model.Payment;
import com.sergis.resort.model.PaymentMethod;

import java.math.BigDecimal;
import java.util.List;

/** Append-only persistence for payments. A negative amount is a refund. */
public interface PaymentRepository {

    int insert(int reservationId, BigDecimal amount, PaymentMethod method,
               String reference, String note, int receivedBy);

    List<Payment> listForReservation(int reservationId);

    /** Sum of all payments and refunds for the reservation; 0 when there are none. */
    BigDecimal sumForReservation(int reservationId);

    /**
     * True when a payment with this method and reference is already recorded anywhere.
     * A transfer reference identifies one payment, so it may not be posted twice.
     */
    boolean existsByReference(PaymentMethod method, String reference);
}
