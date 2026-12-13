package com.sergis.resort.model;

import java.time.LocalDateTime;

/** A chat conversation between a guest and resort staff. */
public record ChatConversation(
        int id,
        String guestName,
        String guestEmail,
        String guestPhone,
        String status,            // OPEN, WAITING_STAFF, RESOLVED, CLOSED
        boolean needsHuman,
        Integer reservationId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String lastMessage,
        LocalDateTime lastMessageAt,
        Integer assignedTo,       // user id of the staff member who claimed it, or null
        String handoffReason,     // why it was handed to a human, or null
        int priority) {           // 2 = payment/booking problem, 1 = group event, 0 = other
}
