package com.sergis.resort.service;

/** The body of a transaction; may fail with a user-facing or permission error. */
@FunctionalInterface
public interface TransactionWork<T> {

    T execute() throws BookingException, AccessDeniedException;
}
