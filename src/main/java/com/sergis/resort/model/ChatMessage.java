package com.sergis.resort.model;

import java.time.LocalDateTime;

/** A single message within a chat conversation. */
public record ChatMessage(
        int id,
        int conversationId,
        String senderType,   // guest, staff, ai
        String senderName,
        String message,
        boolean aiHandled,
        LocalDateTime createdAt) {
}
