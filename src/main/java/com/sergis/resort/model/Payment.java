package com.sergis.resort.model;

import java.math.BigDecimal;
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
        int receivedBy) {
}
