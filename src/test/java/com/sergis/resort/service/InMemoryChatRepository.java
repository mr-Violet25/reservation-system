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
        return seed(guestName, status, needsHuman, updatedAt, 0, null, null);
    }

    ChatConversation seed(String guestName, String status, boolean needsHuman,
                          LocalDateTime updatedAt, int priority,
                          Integer assignedTo, String handoffReason) {
        int id = nextConversationId++;
        ChatConversation conversation = new ChatConversation(id, guestName, null, null,
                status, needsHuman, null, updatedAt, updatedAt, null, null,
                assignedTo, handoffReason, priority);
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
        ChatConversation conversation = conversations.get(conversationId);
        if (conversation != null) {
            conversations.put(conversationId, new ChatConversation(
                    conversation.id(), conversation.guestName(), conversation.guestEmail(),
                    conversation.guestPhone(), conversation.status(), conversation.needsHuman(),
                    conversation.reservationId(), conversation.createdAt(), conversation.updatedAt(),
                    message, createdAt, conversation.assignedTo(), conversation.handoffReason(),
                    conversation.priority()));
        }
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
            int pc = Integer.compare(b.priority(), a.priority());
            if (pc != 0) {
                return pc;
            }
            LocalDateTime at = a.updatedAt();
            LocalDateTime bt = b.updatedAt();
            return bt == null ? -1 : (at == null ? 1 : bt.compareTo(at));
        });
        return result;
    }

    @Override
    public List<ChatConversation> allConversations() {
        List<ChatConversation> result = new ArrayList<>(conversations.values());
        result.sort((a, b) -> {
            int pc = Integer.compare(b.priority(), a.priority());
            if (pc != 0) {
                return pc;
            }
            LocalDateTime at = a.updatedAt();
            LocalDateTime bt = b.updatedAt();
            return bt == null ? -1 : (at == null ? 1 : bt.compareTo(at));
        });
        return result;
    }

    @Override
    public void assignConversation(int conversationId, Integer userId) {
        ChatConversation conversation = conversations.get(conversationId);
        if (conversation == null) {
            return;
        }
        conversations.put(conversationId, new ChatConversation(
                conversation.id(), conversation.guestName(), conversation.guestEmail(),
                conversation.guestPhone(), conversation.status(), conversation.needsHuman(),
                conversation.reservationId(), conversation.createdAt(), conversation.updatedAt(),
                conversation.lastMessage(), conversation.lastMessageAt(),
                userId, conversation.handoffReason(), conversation.priority()));
    }

    @Override
    public List<ChatMessage> messagesFor(int conversationId) {
        List<ChatMessage> conversationMessages = messages.get(conversationId);
        if (conversationMessages == null) {
            return List.of();
        }
        List<ChatMessage> copy = new ArrayList<>(conversationMessages);
        copy.sort((a, b) -> {
            if (a.createdAt() != null && b.createdAt() != null) {
                int cmp = a.createdAt().compareTo(b.createdAt());
                if (cmp != 0) {
                    return cmp;
                }
            } else if (a.createdAt() != null) {
                return -1;
            } else if (b.createdAt() != null) {
                return 1;
            }
            return Integer.compare(a.id(), b.id());
        });
        return copy;
    }

    @Override
    public void staffReply(int conversationId, String senderName, String message) {
        List<ChatMessage> conversationMessages = messages.computeIfAbsent(conversationId,
                ignored -> new ArrayList<>());
        int id = nextMessageId++;
        LocalDateTime now = LocalDateTime.now();
        conversationMessages.add(new ChatMessage(id, conversationId, "staff", senderName,
                message, false, now));
        ChatConversation conversation = conversations.get(conversationId);
        if (conversation != null) {
            conversations.put(conversationId, new ChatConversation(
                    conversation.id(), conversation.guestName(), conversation.guestEmail(),
                    conversation.guestPhone(), "RESOLVED", false, conversation.reservationId(),
                    conversation.createdAt(), now, message, now,
                    conversation.assignedTo(), conversation.handoffReason(), conversation.priority()));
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