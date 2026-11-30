package com.sergis.resort.repo;

import com.sergis.resort.model.Room;
import com.sergis.resort.service.RoomRepository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** JDBC implementation of {@link RoomRepository}. */
public final class JdbcRoomRepository implements RoomRepository {

    private static final String COLUMNS = "id, name, type, capacity, rate_per_night, active";

    private final Database database;

    public JdbcRoomRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<Room> findById(int id) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM rooms WHERE id = ?")) {
                statement.setInt(1, id);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.of(toRoom(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<Room> findAll() {
        return query("SELECT " + COLUMNS + " FROM rooms ORDER BY active DESC, name");
    }

    @Override
    public List<Room> findActive() {
        return query("SELECT " + COLUMNS + " FROM rooms WHERE active = TRUE ORDER BY name");
    }

    @Override
    public int countActive() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM rooms WHERE active = TRUE");
                 ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        });
    }

    @Override
    public boolean nameTaken(String name, Integer exceptId) {
        String sql = "SELECT COUNT(*) FROM rooms WHERE name = ?"
                + (exceptId == null ? "" : " AND id <> ?");
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, name);
                if (exceptId != null) {
                    statement.setInt(2, exceptId);
                }
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1) > 0;
                }
            }
        });
    }

    @Override
    public int insert(String name, String type, int capacity, BigDecimal ratePerNight) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO rooms (name, type, capacity, rate_per_night) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, name);
                statement.setString(2, type);
                statement.setInt(3, capacity);
                statement.setBigDecimal(4, ratePerNight);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException("The database did not return an id for the room", null);
                    }
                    return keys.getInt(1);
                }
            }
        });
    }

    @Override
    public void update(int id, String name, String type, int capacity, BigDecimal ratePerNight) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE rooms SET name = ?, type = ?, capacity = ?, rate_per_night = ? WHERE id = ?")) {
                statement.setString(1, name);
                statement.setString(2, type);
                statement.setInt(3, capacity);
                statement.setBigDecimal(4, ratePerNight);
                statement.setInt(5, id);
                statement.executeUpdate();
                return null;
            }
        });
    }

    @Override
    public void setActive(int id, boolean active) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE rooms SET active = ? WHERE id = ?")) {
                statement.setBoolean(1, active);
                statement.setInt(2, id);
                statement.executeUpdate();
                return null;
            }
        });
    }

    @Override
    public void lock(int id) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT id FROM rooms WHERE id = ? FOR UPDATE")) {
                statement.setInt(1, id);
                // The row lock lives until the surrounding transaction commits or rolls back.
                try (ResultSet rs = statement.executeQuery()) {
                    return null;
                }
            }
        });
    }

    private List<Room> query(String sql) {
        List<Room> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(toRoom(rs));
                }
                return null;
            }
        });
        return result;
    }

    private static Room toRoom(ResultSet rs) throws SQLException {
        return new Room(
                rs.getInt("id"),
                rs.getString("name"),
                rs.getString("type"),
                rs.getInt("capacity"),
                rs.getBigDecimal("rate_per_night"),
                rs.getBoolean("active"));
    }

}
