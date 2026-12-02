package com.sergis.resort.service;

import com.sergis.resort.model.StaffChatMessage;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** In-memory {@link StaffChatRepository} for unit tests. */
final class InMemoryStaffChatRepository implements StaffChatRepository {

    private final List<StaffChatMessage> messages = new ArrayList<>();
    private int nextId = 1;

    @Override
    public List<StaffChatMessage> messages() {
        return new ArrayList<>(messages);
    }

    @Override
    public void send(Integer senderId, String senderName, String senderRole, String message) {
        messages.add(new StaffChatMessage(nextId++, senderId, senderName, senderRole, message,
                LocalDateTime.now()));
    }

    @Override
    public LocalDateTime lastActivity() {
        if (messages.isEmpty()) {
            return null;
        }
        LocalDateTime latest = null;
        for (StaffChatMessage m : messages) {
            if (latest == null || m.createdAt().isAfter(latest)) {
                latest = m.createdAt();
            }
        }
        return latest;
    }

    @Override
    public int count() {
        return messages.size();
    }
}