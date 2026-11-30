package com.sergis.resort.model;

import java.time.LocalDateTime;

/** A person who stays at the resort. Contact fields are optional. */
public record Guest(
        int id,
        String fullName,
        String phone,
        String email,
        String notes,
        LocalDateTime createdAt) {
}
