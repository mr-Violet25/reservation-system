package com.sergis.resort.service;

import com.sergis.resort.model.StaffChatMessage;

import java.time.LocalDateTime;
import java.util.List;

/** Persistence for the internal staff chat between Front Desk and Manager. */
public interface StaffChatRepository {

    /** All staff chat messages, oldest first. */
    List<StaffChatMessage> messages();

    /** Insert a new staff chat message. */
    void send(Integer senderId, String senderName, String senderRole, String message);

    /** Most recent staff chat activity, for polling. */
    LocalDateTime lastActivity();

    /** Total number of staff chat messages. */
    int count();
}