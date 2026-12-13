package com.sergis.resort.service;

import com.sergis.resort.model.Payment;
import com.sergis.resort.model.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** In-memory append-only {@link PaymentRepository}. */
final class InMemoryPaymentRepository implements PaymentRepository {

    private final List<Payment> payments = new ArrayList<>();
    private int nextId = 1;

    @Override
    public int insert(int reservationId, BigDecimal amount, PaymentMethod method,
                      String reference, String note, int receivedBy) {
        int id = nextId++;
        payments.add(new Payment(id, reservationId, amount, method, reference, note,
                LocalDateTime.now(), receivedBy));
        return id;
    }

    @Override
    public List<Payment> listForReservation(int reservationId) {
        List<Payment> result = new ArrayList<>();
        for (Payment payment : payments) {
            if (payment.reservationId() == reservationId) {
                result.add(payment);
            }
        }
        java.util.Collections.reverse(result);
        return result;
    }

    @Override
    public boolean existsByReference(PaymentMethod method, String reference) {
        if (reference == null || reference.isBlank()) {
            return false;
        }
        return payments.stream()
                .anyMatch(payment -> payment.method() == method
                        && reference.equals(payment.reference()));
    }

    @Override
    public BigDecimal sumForReservation(int reservationId) {
        return payments.stream()
                .filter(payment -> payment.reservationId() == reservationId)
                .map(Payment::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
