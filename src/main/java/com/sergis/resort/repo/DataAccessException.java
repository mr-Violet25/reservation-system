package com.sergis.resort.repo;

/**
 * Infrastructure failure (connection lost, constraint violated by a race, bad SQL). The UI
 * logs the stack trace and shows a generic error; the underlying message is not for users.
 */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
