package com.sergis.resort.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A payment against a reservation. A negative amount is a refund. Payments are never
 * edited or deleted; a mistake is corrected with an opposite entry plus a note.
 */
public record Payment(
        int id,
        int reservationId,
        BigDecimal amount,
        PaymentMethod method,
        String reference,
        String note,
        LocalDateTime paidAt,
        int receivedBy,
        InstallmentType installmentType,
        Integer installmentMonths,
        LocalDate nextDueDate) {

    /** Backwards-compatible constructor for payments without an installment label. */
    public Payment(int id, int reservationId, BigDecimal amount, PaymentMethod method,
                   String reference, String note, LocalDateTime paidAt, int receivedBy) {
        this(id, reservationId, amount, method, reference, note, paidAt, receivedBy, null, null, null);
    }

    /** Backwards-compatible constructor for payments without installment metadata. */
    public Payment(int id, int reservationId, BigDecimal amount, PaymentMethod method,
                   String reference, String note, LocalDateTime paidAt, int receivedBy,
                   InstallmentType installmentType) {
        this(id, reservationId, amount, method, reference, note, paidAt, receivedBy,
                installmentType, null, null);
    }
}
