package com.sergis.resort.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A deposit the guest says they paid through the website (GCash, Maya, bank).
 *
 * <p>It is only a claim until a staff member checks the reference; accepting it posts a real
 * payment, rejecting it leaves the booking unpaid.
 */
public record DepositClaim(
        int id,
        int reservationId,
        String guestName,
        String roomName,
        BigDecimal amount,
        PaymentMethod method,
        String reference,
        String proof,
        LocalDateTime createdAt) {
}
