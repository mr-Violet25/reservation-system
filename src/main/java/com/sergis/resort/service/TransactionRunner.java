package com.sergis.resort.service;

/**
 * Runs several repository calls as one atomic unit. The JDBC implementation commits on
 * success and rolls back on any failure, so a reservation and its audit entry can never be
 * written apart.
 *
 * <p>Nested calls join the transaction already running on the thread.
 */
public interface TransactionRunner {

    <T> T run(TransactionWork<T> work) throws BookingException, AccessDeniedException;
}
