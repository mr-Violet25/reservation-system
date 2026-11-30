package com.sergis.resort.service;

import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory {@link ChatRepository} for unit tests. */
final class InMemoryChatRepository implements ChatRepository {

    private final Map<Integer, ChatConversation> conversations = new LinkedHashMap<>();
    private final Map<Integer, List<ChatMessage>> messages = new LinkedHashMap<>();
    private int nextConversationId = 1;
    private int nextMessageId = 1;

    ChatConversation seed(String guestName, String status, boolean needsHuman,
                          LocalDateTime updatedAt) {
        int id = nextConversationId++;
        ChatConversation conversation = new ChatConversation(id, guestName, null, null,
                status, needsHuman, null, updatedAt, updatedAt, null, null);
        conversations.put(id, conversation);
        messages.put(id, new ArrayList<>());
        return conversation;
    }

    void seedMessage(int conversationId, String senderType, String senderName,
                     String message, boolean aiHandled, LocalDateTime createdAt) {
        List<ChatMessage> conversationMessages = messages.computeIfAbsent(conversationId,
                ignored -> new ArrayList<>());
        int id = nextMessageId++;
        conversationMessages.add(new ChatMessage(id, conversationId, senderType, senderName,
                message, aiHandled, createdAt));
    }

    @Override
    public List<ChatConversation> waitingConversations() {
        List<ChatConversation> result = new ArrayList<>();
        for (ChatConversation conversation : conversations.values()) {
            if ("WAITING_STAFF".equals(conversation.status()) || conversation.needsHuman()) {
                result.add(conversation);
            }
        }
        result.sort((a, b) -> {
            LocalDateTime at = a.updatedAt();
            LocalDateTime bt = b.updatedAt();
            return bt == null ? -1 : (at == null ? 1 : bt.compareTo(at));
        });
        return result;
    }

    @Override
    public List<ChatMessage> messagesFor(int conversationId) {
        List<ChatMessage> conversationMessages = messages.get(conversationId);
        return conversationMessages == null ? List.of() : new ArrayList<>(conversationMessages);
    }

    @Override
    public void staffReply(int conversationId, String senderName, String message) {
        List<ChatMessage> conversationMessages = messages.computeIfAbsent(conversationId,
                ignored -> new ArrayList<>());
        int id = nextMessageId++;
        conversationMessages.add(new ChatMessage(id, conversationId, "staff", senderName,
                message, false, LocalDateTime.now()));
        ChatConversation conversation = conversations.get(conversationId);
        if (conversation != null) {
            conversations.put(conversationId, new ChatConversation(
                    conversation.id(), conversation.guestName(), conversation.guestEmail(),
                    conversation.guestPhone(), "RESOLVED", false, conversation.reservationId(),
                    conversation.createdAt(), LocalDateTime.now(), conversation.lastMessage(),
                    conversation.lastMessageAt()));
        }
    }

    @Override
    public LocalDateTime lastChatActivity() {
        LocalDateTime latest = null;
        for (ChatConversation conversation : conversations.values()) {
            LocalDateTime updatedAt = conversation.updatedAt();
            if (updatedAt != null && (latest == null || updatedAt.isAfter(latest))) {
                latest = updatedAt;
            }
        }
        return latest;
    }

    @Override
    public int waitingCount() {
        return waitingConversations().size();
    }
}
