package com.sergis.resort.service;

/**
 * The acting user lacks the permission, or may not perform this particular change
 * (for example demoting the last active administrator). The message explains what
 * is not allowed and is safe to show to the user.
 */
public class AccessDeniedException extends Exception {

    public AccessDeniedException(String message) {
        super(message);
    }
}
