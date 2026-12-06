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

    private final HikariDataSource dataSource;
    /** The connection of the transaction running on this thread, if any. */
    private final ThreadLocal<Connection> transactionConnection = new ThreadLocal<>();

    public Database() {
        this(loadProperties());
    }

    /**
     * Allows tests to point the pool at a dedicated database.
     */
    public Database(Properties properties) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(require(properties, "db.url"));
        config.setUsername(require(properties, "db.username"));
        config.setPassword(properties.getProperty("db.password", ""));
        config.setMaximumPoolSize(intProperty(properties, "db.pool.maximumPoolSize", 5));
        config.setMinimumIdle(intProperty(properties, "db.pool.minimumIdle", 1));
        config.setConnectionTimeout(longProperty(properties, "db.pool.connectionTimeoutMs", 10_000L));
        config.setPoolName("sergis-pool");

        this.dataSource = new HikariDataSource(config);
        LOG.log(java.util.logging.Level.INFO, "Database pool started for {0}", config.getJdbcUrl());
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    /**
     * Runs {@code work} against the transaction's connection when one is bound to this
     * thread, otherwise against a fresh pooled connection that is returned afterwards.
     * This is what lets several repositories take part in one transaction.
     */
    public <T> T withConnection(ConnectionWork<T> work) {
        Connection bound = transactionConnection.get();
        if (bound != null) {
            try {
                return work.run(bound);
            } catch (SQLException e) {
                throw new DataAccessException("Database operation failed", e);
            }
        }
        try (Connection connection = dataSource.getConnection()) {
            return work.run(connection);
        } catch (SQLException e) {
            throw new DataAccessException("Database operation failed", e);
        }
    }

    boolean isInTransaction() {
        return transactionConnection.get() != null;
    }

    Connection beginTransaction() throws SQLException {
        Connection connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        transactionConnection.set(connection);
        return connection;
    }

    void endTransaction(Connection connection) {
        transactionConnection.remove();
        try {
            connection.setAutoCommit(true);
        } catch (SQLException e) {
            LOG.log(java.util.logging.Level.WARNING, "Could not reset auto-commit", e);
        }
        try {
            // Without this the pool drains one connection per transaction, then every
            // later request times out.
            connection.close();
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
        dataSource.close();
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
