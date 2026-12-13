package com.sergis.resort.repo;

import com.sergis.resort.model.ChatConversation;
import com.sergis.resort.model.ChatMessage;
import com.sergis.resort.service.ChatRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** JDBC implementation of {@link ChatRepository}. */
public final class JdbcChatRepository implements ChatRepository {

    private static final String CONVERSATION_BASE = "SELECT c.id, c.guest_name, c.guest_email, "
            + "c.guest_phone, c.status, c.needs_human, c.reservation_id, c.created_at, c.updated_at, "
            + "c.assigned_to, c.handoff_reason, c.priority, "
            + "(SELECT m.message FROM chat_messages m WHERE m.conversation_id = c.id "
            + " ORDER BY m.id DESC LIMIT 1) AS last_message FROM conversations c";

    private static final String MESSAGE_BASE = "SELECT id, conversation_id, sender_type, sender_name, "
            + "message, ai_handled, created_at FROM chat_messages";

    private final Database database;

    public JdbcChatRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public List<ChatConversation> waitingConversations() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    CONVERSATION_BASE
                            + " WHERE c.status = 'WAITING_STAFF' OR c.needs_human = TRUE"
                            + " OR (c.status = 'RESOLVED'"
                            + "      AND c.updated_at >= DATE_SUB(NOW(), INTERVAL 1 DAY))"
                            + " ORDER BY c.priority DESC,"
                            + " (c.status = 'WAITING_STAFF' OR c.needs_human = TRUE) DESC,"
                            + " c.updated_at DESC")) {
                try (ResultSet rs = statement.executeQuery()) {
                    List<ChatConversation> result = new ArrayList<>();
                    while (rs.next()) {
                        result.add(toConversation(rs));
                    }
                    return result;
                }
            }
        });
    }

    @Override
    public List<ChatMessage> messagesFor(int conversationId) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    MESSAGE_BASE + " WHERE conversation_id = ? ORDER BY created_at ASC, id ASC")) {
                statement.setInt(1, conversationId);
                try (ResultSet rs = statement.executeQuery()) {
                    List<ChatMessage> result = new ArrayList<>();
                    while (rs.next()) {
                        result.add(toMessage(rs));
                    }
                    return result;
                }
            }
        });
    }

    @Override
    public void staffReply(int conversationId, String senderName, String message) {
        database.withConnection(connection -> {
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO chat_messages (conversation_id, sender_type, sender_name, "
                            + "message, ai_handled) VALUES (?, 'staff', ?, ?, FALSE)")) {
                insert.setInt(1, conversationId);
                insert.setString(2, senderName);
                insert.setString(3, message);
                insert.executeUpdate();
            }
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE conversations SET status = 'RESOLVED', needs_human = FALSE "
                            + "WHERE id = ? AND (status = 'WAITING_STAFF' OR needs_human = TRUE)")) {
                update.setInt(1, conversationId);
                update.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public LocalDateTime lastChatActivity() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT MAX(updated_at) AS latest FROM conversations")) {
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
    public int waitingCount() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM conversations WHERE status = 'WAITING_STAFF'"
                            + " OR needs_human = TRUE")) {
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    @Override
    public List<ChatConversation> allConversations() {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    CONVERSATION_BASE + " ORDER BY c.priority DESC, c.updated_at DESC")) {
                try (ResultSet rs = statement.executeQuery()) {
                    List<ChatConversation> result = new ArrayList<>();
                    while (rs.next()) {
                        result.add(toConversation(rs));
                    }
                    return result;
                }
            }
        });
    }

    @Override
    public void assignConversation(int conversationId, Integer userId) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE conversations SET assigned_to = ? WHERE id = ?")) {
                if (userId == null) {
                    statement.setNull(1, java.sql.Types.INTEGER);
                } else {
                    statement.setInt(1, userId);
                }
                statement.setInt(2, conversationId);
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static ChatConversation toConversation(ResultSet rs) throws java.sql.SQLException {
        return new ChatConversation(
                rs.getInt("id"),
                rs.getString("guest_name"),
                rs.getString("guest_email"),
                rs.getString("guest_phone"),
                rs.getString("status"),
                rs.getBoolean("needs_human"),
                rs.getObject("reservation_id", Integer.class),
                toDateTime(rs, "created_at"),
                toDateTime(rs, "updated_at"),
                rs.getString("last_message"), null,
                rs.getObject("assigned_to", Integer.class),
                rs.getString("handoff_reason"),
                rs.getInt("priority"));
    }

    private static ChatMessage toMessage(ResultSet rs) throws java.sql.SQLException {
        return new ChatMessage(
                rs.getInt("id"),
                rs.getInt("conversation_id"),
                rs.getString("sender_type"),
                rs.getString("sender_name"),
                rs.getString("message"),
                rs.getBoolean("ai_handled"),
                toDateTime(rs, "created_at"));
    }

    private static LocalDateTime toDateTime(ResultSet rs, String column)
            throws java.sql.SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toLocalDateTime();
    }
}
