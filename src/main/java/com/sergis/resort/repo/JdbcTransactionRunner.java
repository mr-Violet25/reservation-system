package com.sergis.resort.repo;

import com.sergis.resort.service.AccessDeniedException;
import com.sergis.resort.service.BookingException;
import com.sergis.resort.service.TransactionRunner;
import com.sergis.resort.service.TransactionWork;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Commits on success and rolls back on any failure, including runtime errors. */
public final class JdbcTransactionRunner implements TransactionRunner {

    private static final Logger LOG = Logger.getLogger(JdbcTransactionRunner.class.getName());

    private final Database database;

    public JdbcTransactionRunner(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public <T> T run(TransactionWork<T> work) throws BookingException, AccessDeniedException {
        if (database.isInTransaction()) {
            return work.execute();
        }

        Connection connection = null;
        try {
            connection = database.beginTransaction();
            try {
                T result = work.execute();
                connection.commit();
                return result;
            } catch (BookingException | AccessDeniedException | RuntimeException e) {
                rollback(connection);
                throw e;
            }
        } catch (SQLException e) {
            throw new DataAccessException("The transaction could not be completed", e);
        } finally {
            if (connection != null) {
                database.endTransaction(connection);
            }
        }
    }

    private static void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            // The original failure is what the caller needs; log and carry on.
            LOG.log(Level.SEVERE, "Rollback failed", e);
        }
    }
}
