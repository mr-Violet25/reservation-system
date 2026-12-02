package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.StaffChatMessage;
import com.sergis.resort.model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Internal staff chat: Front Desk and Manager can message each other. */
public final class StaffChatService {

    private final StaffChatRepository chat;

    public StaffChatService(StaffChatRepository chat) {
        this.chat = Objects.requireNonNull(chat, "chat");
    }

    /** All staff chat messages, oldest first. */
    public List<StaffChatMessage> messages(User actor) throws AccessDeniedException {
        requireStaff(actor);
        return chat.messages();
    }

    /** Send a message as the actor. */
    public void send(User actor, String message) throws AccessDeniedException, BookingException {
        requireStaff(actor);
        if (message == null || message.isBlank()) {
            throw new BookingException("Type a message before sending.");
        }
        chat.send(actor.id(), actor.fullName(), actor.role().name(), message.trim());
    }

    /** Most recent staff chat activity, for polling. */
    public LocalDateTime lastActivity(User actor) throws AccessDeniedException {
        requireStaff(actor);
        return chat.lastActivity();
    }

    private static void requireStaff(User actor) throws AccessDeniedException {
        if (actor == null) {
            throw new AccessDeniedException("You must be logged in to do that.");
        }
        if (!actor.active()) {
            throw new AccessDeniedException("Your account is deactivated.");
        }
        if (actor.role() != Role.FRONT_DESK && actor.role() != Role.MANAGER) {
            throw new AccessDeniedException("Only front desk and manager staff can use staff chat.");
        }
    }
}