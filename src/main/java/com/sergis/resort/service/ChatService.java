package com.sergis.resort.service;

import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.model.Permission;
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
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return chat.waitingConversations();
    }

    /** Message history for one conversation, oldest first. */
    public List<ChatMessage> conversationMessages(User actor, int conversationId)
            throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return chat.messagesFor(conversationId);
    }

    /** Staff replies to a waiting conversation and marks it resolved. */
    public void staffReply(User actor, int conversationId, String senderName, String message)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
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
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return chat.lastChatActivity();
    }

    /** Number of conversations waiting for staff. */
    public int waitingCount(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_RESERVATIONS);
        return chat.waitingCount();
    }
}
