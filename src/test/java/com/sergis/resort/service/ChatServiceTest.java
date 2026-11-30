package com.sergis.resort.service;

import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.model.User;
import com.sergis.resort.model.Role;
import com.sergis.resort.service.BookingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatServiceTest {

    private InMemoryChatRepository chatRepository;
    private InMemoryUserRepository users;
    private User actor;
    private ChatService chat;

    @BeforeEach
    void setUp() {
        chatRepository = new InMemoryChatRepository();
        users = new InMemoryUserRepository();
        int id = users.insert("manager", "Manager User", "unused-hash", Role.MANAGER);
        actor = users.findById(id).orElseThrow();
        chat = new ChatService(chatRepository);
    }

    @Test
    void waitingConversationsReturnsOnlyWaiting() throws Exception {
        chatRepository.seed("Alice Guest", "OPEN", false, LocalDateTime.now());
        chatRepository.seed("Bob Guest", "WAITING_STAFF", true, LocalDateTime.now());
        chatRepository.seed("Carol Guest", "RESOLVED", false, LocalDateTime.now());

        List<ChatConversation> waiting = chat.waitingConversations(actor);
        assertEquals(1, waiting.size());
        assertEquals("Bob Guest", waiting.get(0).guestName());
    }

    @Test
    void waitingCountMatchesWaitingConversations() throws Exception {
        chatRepository.seed("Alice Guest", "WAITING_STAFF", true, LocalDateTime.now());
        chatRepository.seed("Bob Guest", "WAITING_STAFF", true, LocalDateTime.now());

        assertEquals(2, chat.waitingCount(actor));
    }

    @Test
    void conversationMessagesReturnsHistory() throws Exception {
        chatRepository.seed("Alice Guest", "WAITING_STAFF", true, LocalDateTime.now());
        chatRepository.seedMessage(1, "guest", "Alice Guest", "Hi, what time is check-in?", false,
                LocalDateTime.parse("2026-12-01T09:00:00"));

        List<ChatMessage> messages = chat.conversationMessages(actor, 1);
        assertEquals(1, messages.size());
        assertEquals("Alice Guest", messages.get(0).senderName());
        assertEquals("Hi, what time is check-in?", messages.get(0).message());
    }

    @Test
    void staffReplyResolvesConversation() throws Exception {
        chatRepository.seed("Alice Guest", "WAITING_STAFF", true, LocalDateTime.now());

        chat.staffReply(actor, 1, "Manager User", "Check-in is at 14:00.");

        List<ChatConversation> waiting = chat.waitingConversations(actor);
        assertEquals(0, waiting.size());
        List<ChatMessage> messages = chat.conversationMessages(actor, 1);
        assertEquals(1, messages.size());
        assertEquals("Manager User", messages.get(0).senderName());
        assertEquals("Check-in is at 14:00.", messages.get(0).message());
        assertEquals("staff", messages.get(0).senderType());
    }

    @Test
    void staffReplyRejectsEmptyName() throws Exception {
        chatRepository.seed("Alice Guest", "WAITING_STAFF", true, LocalDateTime.now());
        assertThrows(BookingException.class,
                () -> chat.staffReply(actor, 1, "   ", "Hello"));
    }

    @Test
    void staffReplyRejectsEmptyMessage() throws Exception {
        chatRepository.seed("Alice Guest", "WAITING_STAFF", true, LocalDateTime.now());
        assertThrows(BookingException.class,
                () -> chat.staffReply(actor, 1, "Manager User", ""));
    }

    @Test
    void lastChatActivityReturnsMostRecent() throws Exception {
        chatRepository.seed("Alice Guest", "WAITING_STAFF", true,
                LocalDateTime.parse("2026-12-01T09:00:00"));
        chatRepository.seed("Bob Guest", "OPEN", false,
                LocalDateTime.parse("2026-12-01T10:00:00"));

        LocalDateTime latest = chat.lastChatActivity(actor);
        assertEquals(LocalDateTime.parse("2026-12-01T10:00:00"), latest);
    }
}
