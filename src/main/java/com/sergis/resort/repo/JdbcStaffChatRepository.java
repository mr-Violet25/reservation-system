package com.sergis.resort.repo;

import com.sergis.resort.model.StaffChatMessage;
import com.sergis.resort.service.StaffChatRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** JDBC implementation of {@link StaffChatRepository}. */
public final class JdbcStaffChatRepository implements StaffChatRepository {

    private static final int LIMIT = 500;

    private final Database database;

    public JdbcStaffChatRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public List<StaffChatMessage> messages() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT id, sender_id, sender_name, sender_role, message, created_at "
                            + "FROM staff_chat_messages ORDER BY created_at ASC, id ASC LIMIT ?")) {
                statement.setInt(1, LIMIT);
                try (ResultSet rs = statement.executeQuery()) {
                    List<StaffChatMessage> result = new ArrayList<>();
                    while (rs.next()) {
                        result.add(toMessage(rs));
                    }
                    return result;
                }
            }
        });
    }

    @Override
    public void send(Integer senderId, String senderName, String senderRole, String message) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO staff_chat_messages (sender_id, sender_name, sender_role, message) "
                            + "VALUES (?, ?, ?, ?)")) {
                if (senderId == null) {
                    statement.setNull(1, java.sql.Types.INTEGER);
                } else {
                    statement.setInt(1, senderId);
                }
                statement.setString(2, senderName);
                statement.setString(3, senderRole);
                statement.setString(4, message);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public LocalDateTime lastActivity() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT MAX(created_at) AS latest FROM staff_chat_messages")) {
                try (ResultSet rs = statement.executeQuery()) {
                    if (rs.next()) {
                        Timestamp ts = rs.getTimestamp("latest");
                        return ts == null ? null : ts.toLocalDateTime();
                    }
                    return null;
                }
            }
        });
    }

    @Override
    public int count() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM staff_chat_messages")) {
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    private static StaffChatMessage toMessage(ResultSet rs) throws java.sql.SQLException {
        int id = rs.getInt("id");
        Object senderId = rs.getObject("sender_id");
        return new StaffChatMessage(
                id,
                senderId == null ? null : ((Number) senderId).intValue(),
                rs.getString("sender_name"),
                rs.getString("sender_role"),
                rs.getString("message"),
                toDateTime(rs, "created_at"));
    }

    private static LocalDateTime toDateTime(ResultSet rs, String column)
            throws java.sql.SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toLocalDateTime();
    }
}