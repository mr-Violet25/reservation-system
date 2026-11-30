package com.sergis.resort.service;

/** Runs the work directly; unit tests use in-memory repositories and need no rollback. */
final class ImmediateTransactionRunner implements TransactionRunner {

    @Override
    public <T> T run(TransactionWork<T> work) throws BookingException, AccessDeniedException {
        return work.execute();
    }
}
