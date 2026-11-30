package com.sergis.resort.service;

import com.sergis.resort.model.User;

/**
 * A user together with the stored password hash. Only the authentication path needs this;
 * the hash never reaches the UI or a log line.
 */
public record UserCredentials(User user, String passwordHash) {
}
