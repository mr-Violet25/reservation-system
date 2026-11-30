package com.sergis.resort.repo;

import com.sergis.resort.model.Guest;
import com.sergis.resort.service.GuestRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** JDBC implementation of {@link GuestRepository}. */
public final class JdbcGuestRepository implements GuestRepository {

    private static final String COLUMNS =
            "id, full_name, phone, email, notes, created_at";

    private final Database database;

    public JdbcGuestRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<Guest> findById(int id) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM guests WHERE id = ?")) {
                statement.setInt(1, id);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next() ? Optional.of(toGuest(rs)) : Optional.empty();
                }
            }
        });
    }

    @Override
    public List<Guest> search(String query, int limit) {
        boolean blank = query == null || query.isBlank();
        String sql = blank
                ? "SELECT " + COLUMNS + " FROM guests ORDER BY full_name LIMIT ?"
                : "SELECT " + COLUMNS + " FROM guests "
                        + "WHERE full_name LIKE ? OR phone LIKE ? OR email LIKE ? "
                        + "ORDER BY full_name LIMIT ?";

        List<Guest> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                if (blank) {
                    statement.setInt(1, limit);
                } else {
                    String like = "%" + query.trim() + "%";
                    statement.setString(1, like);
                    statement.setString(2, like);
                    statement.setString(3, like);
                    statement.setInt(4, limit);
                }
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(toGuest(rs));
                    }
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public int insert(String fullName, String phone, String email, String notes) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO guests (full_name, phone, email, notes) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, fullName);
                setNullable(statement, 2, phone);
                setNullable(statement, 3, email);
                setNullable(statement, 4, notes);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException("The database did not return an id for the guest", null);
                    }
                    return keys.getInt(1);
                }
            }
        });
    }

    @Override
    public void update(int id, String fullName, String phone, String email, String notes) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE guests SET full_name = ?, phone = ?, email = ?, notes = ? WHERE id = ?")) {
                statement.setString(1, fullName);
                setNullable(statement, 2, phone);
                setNullable(statement, 3, email);
                setNullable(statement, 4, notes);
                statement.setInt(5, id);
                statement.executeUpdate();
                return null;
            }
        });
    }

    private static void setNullable(PreparedStatement statement, int index, String value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    private static Guest toGuest(ResultSet rs) throws SQLException {
        Timestamp createdAt = rs.getTimestamp("created_at");
        return new Guest(
                rs.getInt("id"),
                rs.getString("full_name"),
                rs.getString("phone"),
                rs.getString("email"),
                rs.getString("notes"),
                createdAt == null ? null : createdAt.toLocalDateTime());
    }
}
