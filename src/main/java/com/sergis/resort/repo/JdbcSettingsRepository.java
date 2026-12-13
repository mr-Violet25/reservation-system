package com.sergis.resort.repo;

import com.sergis.resort.service.SettingsRepository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.sql.ResultSet;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Reads settings from the key/value table. */
public final class JdbcSettingsRepository implements SettingsRepository {

    private static final Logger LOG = Logger.getLogger(JdbcSettingsRepository.class.getName());
    private static final int DEFAULT_FRONT_DESK_DISCOUNT = 10;
    private static final int DEFAULT_IDLE_MINUTES = 10;
    private static final int DEFAULT_ONLINE_CANCEL_HOURS = 24;
    private static final LocalTime DEFAULT_CHECK_IN_TIME = LocalTime.of(14, 0);
    private static final LocalTime DEFAULT_CHECK_OUT_TIME = LocalTime.of(12, 0);

    private final Database database;

    public JdbcSettingsRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public int frontDeskMaxDiscountPercent() {
        return integer("front_desk_max_discount_percent", DEFAULT_FRONT_DESK_DISCOUNT);
    }

    @Override
    public BigDecimal taxPercent() {
        return decimal("tax_percent");
    }

    @Override
    public BigDecimal serviceChargePercent() {
        return decimal("service_charge_percent");
    }

    @Override
    public int desktopIdleMinutes() {
        return integer("desktop_idle_minutes", DEFAULT_IDLE_MINUTES);
    }

    @Override
    public int onlineCancelHours() {
        return integer("online_cancel_hours", DEFAULT_ONLINE_CANCEL_HOURS);
    }

    @Override
    public LocalTime checkInTime() {
        return time("check_in_time", DEFAULT_CHECK_IN_TIME);
    }

    @Override
    public LocalTime checkOutTime() {
        return time("check_out_time", DEFAULT_CHECK_OUT_TIME);
    }

    @Override
    public String icalToken() {
        String value = read("ical_token");
        return value == null ? "" : value.trim();
    }

    @Override
    public void update(String key, String value) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO settings (setting_key, setting_value) VALUES (?, ?) "
                            + "ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value)")) {
                statement.setString(1, key);
                statement.setString(2, value);
                statement.executeUpdate();
                return null;
            }
        });
    }

    private int integer(String key, int fallback) {
        String value = read(key);
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            LOG.log(Level.WARNING, "Ignoring invalid setting ''{0}'' value ''{1}''", new Object[] {key, value});
            return fallback;
        }
    }

    private LocalTime time(String key, LocalTime fallback) {
        String value = read(key);
        if (value == null) {
            return fallback;
        }
        try {
            // Accept both "14:00" and "14:00:00", the two shapes MySQL and the panel write.
            return LocalTime.parse(value.trim());
        } catch (DateTimeParseException e) {
            LOG.log(Level.WARNING, "Ignoring invalid setting ''{0}'' value ''{1}''", new Object[] {key, value});
            return fallback;
        }
    }

    private BigDecimal decimal(String key) {
        String value = read(key);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal parsed = new BigDecimal(value.trim());
            return parsed.signum() < 0 ? BigDecimal.ZERO : parsed;
        } catch (NumberFormatException e) {
            LOG.log(Level.WARNING, "Ignoring invalid setting ''{0}'' value ''{1}''", new Object[] {key, value});
            return BigDecimal.ZERO;
        }
    }

    private String read(String key) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT setting_value FROM settings WHERE setting_key = ?")) {
                statement.setString(1, key);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }
        });
    }
}
