package com.sergis.resort.repo;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Owns the application's connection pool. The only class that knows how to reach
 * MySQL; everything else asks it for a {@link Connection}.
 *
 * <p>Settings are read from, in order, the file named by {@code -Dresort.config}, a
 * {@code db.properties} in the working directory (the install folder for the packaged app),
 * or the classpath. The packaged JAR carries no credentials, so an operator can point it at
 * another database without rebuilding.
 */
public final class Database implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(Database.class.getName());
    private static final String CONFIG_RESOURCE = "db.properties";

    private final HikariDataSource dataSource; // the actual connection pool (HikariCP)
    /** The connection of the transaction running on this thread, if any. */
    private final ThreadLocal<Connection> transactionConnection = new ThreadLocal<>(); // holds one connection per thread while a transaction is open

    public Database() {
        this(loadProperties());
    }

    /**
     * Allows tests to point the pool at a dedicated database.
     */
    public Database(Properties properties) {
        HikariConfig config = new HikariConfig(); // build the pool settings
        config.setJdbcUrl(require(properties, "db.url")); // where MySQL is (e.g. jdbc:mysql://...)
        config.setUsername(require(properties, "db.username")); // DB login user
        config.setPassword(properties.getProperty("db.password", "")); // DB login password (empty by default)
        config.setMaximumPoolSize(intProperty(properties, "db.pool.maximumPoolSize", 5)); // max open connections
        config.setMinimumIdle(intProperty(properties, "db.pool.minimumIdle", 1)); // connections kept warm
        config.setConnectionTimeout(longProperty(properties, "db.pool.connectionTimeoutMs", 10_000L)); // wait time for a free connection
        config.setPoolName("sergis-pool"); // name shown in logs/monitoring

        this.dataSource = new HikariDataSource(config); // create the pool
        LOG.log(java.util.logging.Level.INFO, "Database pool started for {0}", config.getJdbcUrl()); // log the DB URL we connected to
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection(); // borrow one connection from the pool
    }

    /**
     * Runs {@code work} against the transaction's connection when one is bound to this
     * thread, otherwise against a fresh pooled connection that is returned afterwards.
     * This is what lets several repositories take part in one transaction.
     */
    public <T> T withConnection(ConnectionWork<T> work) {
        Connection bound = transactionConnection.get(); // is a transaction open on this thread?
        if (bound != null) {
            try {
                return work.run(bound);
            } catch (SQLException e) {
                throw new DataAccessException("Database operation failed", e);
            }
        }
        try (Connection connection = dataSource.getConnection()) { // no transaction: borrow, use, return (auto-close)
            return work.run(connection);
        } catch (SQLException e) {
            throw new DataAccessException("Database operation failed", e);
        }
    }

    boolean isInTransaction() {
        return transactionConnection.get() != null;
    }

    Connection beginTransaction() throws SQLException {
        Connection connection = dataSource.getConnection(); // borrow a connection
        connection.setAutoCommit(false); // turn off auto-commit so we control the transaction
        transactionConnection.set(connection); // bind it to this thread
        return connection;
    }

    void endTransaction(Connection connection) {
        transactionConnection.remove(); // unbind from this thread
        try {
            connection.setAutoCommit(true); // reset for reuse
        } catch (SQLException e) {
            LOG.log(java.util.logging.Level.WARNING, "Could not reset auto-commit", e);
        }
        try {
            // Without this the pool drains one connection per transaction, then every
            // later request times out.
            connection.close(); // return the connection to the pool (must do this or pool drains)
        } catch (SQLException e) {
            LOG.log(java.util.logging.Level.WARNING, "Could not return a connection to the pool", e);
        }
    }

    /** SQL that a repository runs on the current or a fresh connection. */
    @FunctionalInterface
    public interface ConnectionWork<T> {
        T run(Connection connection) throws SQLException;
    }

    @Override
    public void close() {
        dataSource.close(); // shut down the pool when the app closes
        LOG.info("Database pool closed");
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();

        String override = System.getProperty("resort.config");
        if (override != null && !override.isBlank()) {
            Path path = Path.of(override.trim());
            if (!Files.isRegularFile(path)) {
                throw new IllegalStateException(
                        "resort.config points at " + path.toAbsolutePath()
                                + ", but no such file exists.");
            }
            load(properties, path);
            return properties;
        }

        // Installed copies keep the configuration next to the JAR; the launcher starts the
        // process in that folder, so an operator can change the database without rebuilding.
        Path local = Path.of(CONFIG_RESOURCE);
        if (Files.isRegularFile(local)) {
            load(properties, local);
            return properties;
        }

        try (InputStream in = Database.class.getClassLoader().getResourceAsStream(CONFIG_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(
                        CONFIG_RESOURCE + " not found. Put " + CONFIG_RESOURCE
                                + " next to the application, pass -Dresort.config=<path>, or copy "
                                + CONFIG_RESOURCE + ".example to src/main/resources/" + CONFIG_RESOURCE
                                + " for a development build.");
            }
            properties.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + CONFIG_RESOURCE, e);
        }
        return properties;
    }

    private static void load(Properties properties, Path path) {
        try (InputStream in = Files.newInputStream(path)) {
            properties.load(in);
            LOG.info("Database settings loaded from " + path.toAbsolutePath());
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + path.toAbsolutePath(), e);
        }
    }

    private static String require(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required property '" + key + "' in " + CONFIG_RESOURCE);
        }
        return value;
    }

    private static int intProperty(Properties properties, String key, int fallback) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Property '" + key + "' must be an integer but was '" + value + "'", e);
        }
    }

    private static long longProperty(Properties properties, String key, long fallback) {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Property '" + key + "' must be a number but was '" + value + "'", e);
        }
    }
}
