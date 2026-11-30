package com.sergis.resort.repo;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;
import java.util.logging.Logger;

/**
 * Owns the application's connection pool. The only class that knows how to reach
 * MySQL; everything else asks it for a {@link Connection}.
 *
 * <p>Settings come from {@code db.properties} on the classpath, which is git-ignored.
 * When it is missing, construction fails with a message pointing at
 * {@code db.properties.example} instead of a bare {@link NullPointerException}.
 */
public final class Database implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(Database.class.getName());
    private static final String CONFIG_RESOURCE = "db.properties";

    private final HikariDataSource dataSource;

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

    @Override
    public void close() {
        dataSource.close();
        LOG.info("Database pool closed");
    }

    private static Properties loadProperties() {
        Properties properties = new Properties();
        try (InputStream in = Database.class.getClassLoader().getResourceAsStream(CONFIG_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(
                        CONFIG_RESOURCE + " not found on the classpath. Copy "
                                + CONFIG_RESOURCE + ".example to src/main/resources/" + CONFIG_RESOURCE
                                + " and fill in your database credentials.");
            }
            properties.load(in);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + CONFIG_RESOURCE, e);
        }
        return properties;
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
