package com.sergis.resort.model;

import java.time.LocalDateTime;

/** A single message in the internal staff chat (Front Desk <-> Manager). */
public record StaffChatMessage(
        int id,
        Integer senderId,
        String senderName,
        String senderRole,
        String message,
        LocalDateTime createdAt) {
}