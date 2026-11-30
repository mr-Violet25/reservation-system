package com.sergis.resort.security;

import at.favre.lib.crypto.bcrypt.BCrypt;

/**
 * BCrypt wrapper. Cost 12 is deliberately slow, which is what makes offline guessing
 * expensive. Passwords are never stored, logged or echoed anywhere in plain text.
 */
public final class PasswordHasher {

    private static final int COST = 12;

    public String hash(String password) {
        return BCrypt.withDefaults().hashToString(COST, password.toCharArray());
    }

    /** @return true when {@code password} matches the stored BCrypt hash */
    public boolean verify(String password, String hash) {
        if (password == null || hash == null || hash.isBlank()) {
            return false;
        }
        return BCrypt.verifyer().verify(password.toCharArray(), hash).verified;
    }
}
