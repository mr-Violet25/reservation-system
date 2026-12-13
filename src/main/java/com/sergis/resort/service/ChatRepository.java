package com.sergis.resort.service;

import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;

import java.time.LocalDateTime;
import java.util.List;

/** Persistence for real-time chat conversations and messages. */
public interface ChatRepository {

    /** Conversations a staff member should look at: waiting for a human reply. */
    List<ChatConversation> waitingConversations();

    /** All conversations, newest activity first (for the "All" filter). */
    List<ChatConversation> allConversations();

    /** Assign a conversation to a staff member (null unassigns). */
    void assignConversation(int conversationId, Integer userId);

    /** Message history for one conversation, oldest first. */
    List<ChatMessage> messagesFor(int conversationId);

    /** Insert a staff reply and mark the conversation resolved. */
    void staffReply(int conversationId, String senderName, String message);

    /** Most recent conversation activity, for the poller's watermark. */
    LocalDateTime lastChatActivity();

    /** Number of conversations waiting for staff. */
    int waitingCount();
}
