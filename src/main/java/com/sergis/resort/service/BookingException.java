package com.sergis.resort.service;

/**
 * A problem the user can correct, such as bad dates, a taken room or an invalid password.
 * The message is safe to show in a warning dialog.
 */
public class BookingException extends Exception {

    public BookingException(String message) {
        super(message);
    }

    public BookingException(String message, Throwable cause) {
        super(message, cause);
    }
}
