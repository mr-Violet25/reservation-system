package com.sergis.resort.service;

import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Chat service: waiting conversations, message history, and staff replies. */
public final class ChatService {

    private final ChatRepository chat;

    public ChatService(ChatRepository chat) {
        this.chat = Objects.requireNonNull(chat, "chat");
    }

    /** Conversations waiting for a staff reply. */
    public List<ChatConversation> waitingConversations(User actor)
            throws AccessDeniedException {
        requireChatAccess(actor);
        return chat.waitingConversations();
    }

    /** All conversations, newest activity first. */
    public List<ChatConversation> allConversations(User actor)
            throws AccessDeniedException {
        requireChatAccess(actor);
        return chat.allConversations();
    }

    /** Assign a conversation to a staff member (null unassigns). */
    public void assignConversation(User actor, int conversationId, Integer userId)
            throws AccessDeniedException {
        requireChatAccess(actor);
        chat.assignConversation(conversationId, userId);
    }

    /** Message history for one conversation, oldest first. */
    public List<ChatMessage> conversationMessages(User actor, int conversationId)
            throws AccessDeniedException {
        requireChatAccess(actor);
        return chat.messagesFor(conversationId);
    }

    /** Staff replies to a waiting conversation and marks it resolved. */
    public void staffReply(User actor, int conversationId, String senderName, String message)
            throws AccessDeniedException, BookingException {
        requireChatAccess(actor);
        if (senderName == null || senderName.isBlank()) {
            throw new BookingException("Your name is required to send a reply.");
        }
        if (message == null || message.isBlank()) {
            throw new BookingException("Type a reply before sending.");
        }
        chat.staffReply(conversationId, senderName.trim(), message.trim());
    }

    /** Most recent conversation activity, for the poller's watermark. */
    public LocalDateTime lastChatActivity(User actor) throws AccessDeniedException {
        requireChatAccess(actor);
        return chat.lastChatActivity();
    }

    /** Number of conversations waiting for staff. */
    public int waitingCount(User actor) throws AccessDeniedException {
        requireChatAccess(actor);
        return chat.waitingCount();
    }

    private static void requireChatAccess(User actor) throws AccessDeniedException {
        if (actor == null) {
            throw new AccessDeniedException("You must be logged in to do that.");
        }
        if (!actor.active()) {
            throw new AccessDeniedException("Your account is deactivated.");
        }
        if (actor.role() != Role.FRONT_DESK && actor.role() != Role.MANAGER) {
            throw new AccessDeniedException("Only front desk and manager staff can use chat.");
        }
    }
}
