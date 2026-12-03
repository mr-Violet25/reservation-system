package com.sergis.resort.repo;

import com.sergis.resort.model.HousekeepingStatus;
import com.sergis.resort.service.HousekeepingRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** JDBC implementation of {@link HousekeepingRepository}. */
public final class JdbcHousekeepingRepository implements HousekeepingRepository {

    private final Database database;

    public JdbcHousekeepingRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Map<Integer, HousekeepingStatus> all() {
        Map<Integer, HousekeepingStatus> result = new LinkedHashMap<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT room_id, status FROM room_housekeeping");
                 ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getInt("room_id"),
                            HousekeepingStatus.fromDb(rs.getString("status")));
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public void set(int roomId, HousekeepingStatus status, Integer updatedBy) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO room_housekeeping (room_id, status, updated_by) VALUES (?, ?, ?) "
                            + "ON DUPLICATE KEY UPDATE status = VALUES(status), "
                            + "updated_by = VALUES(updated_by), updated_at = CURRENT_TIMESTAMP")) {
                statement.setInt(1, roomId);
                statement.setString(2, status.name());
                if (updatedBy == null) {
                    statement.setNull(3, java.sql.Types.INTEGER);
                } else {
                    statement.setInt(3, updatedBy);
                }
                statement.executeUpdate();
                return null;
            }
        });
    }
}
