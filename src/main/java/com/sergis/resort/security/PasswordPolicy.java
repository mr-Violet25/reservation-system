package com.sergis.resort.security;

import com.sergis.resort.service.BookingException;

/**
 * The one password rule set, applied wherever a password is set: first admin, new user,
 * reset and change. BCrypt only reads the first 72 bytes, so longer inputs are rejected
 * rather than silently truncated.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password) throws BookingException {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new BookingException(
                    "Password must be at least " + MIN_LENGTH + " characters long.");
        }
        if (password.length() > MAX_LENGTH) {
            throw new BookingException(
                    "Password must be at most " + MAX_LENGTH + " characters long.");
        }
    }
}
