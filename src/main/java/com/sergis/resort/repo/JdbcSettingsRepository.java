package com.sergis.resort.repo;

import com.sergis.resort.service.SettingsRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Reads settings from the key/value table. */
public final class JdbcSettingsRepository implements SettingsRepository {

    private static final Logger LOG = Logger.getLogger(JdbcSettingsRepository.class.getName());
    private static final int DEFAULT_FRONT_DESK_DISCOUNT = 10;

    private final Database database;

    public JdbcSettingsRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public int frontDeskMaxDiscountPercent() {
        String value = database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT setting_value FROM settings WHERE setting_key = ?")) {
                statement.setString(1, "front_desk_max_discount_percent");
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }
        });

        if (value == null) {
            return DEFAULT_FRONT_DESK_DISCOUNT;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            LOG.log(Level.WARNING, "Ignoring invalid front-desk discount setting ''{0}''", value);
            return DEFAULT_FRONT_DESK_DISCOUNT;
        }
    }
}
