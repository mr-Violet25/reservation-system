package com.sergis.resort.repo;

import com.sergis.resort.service.AuditRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Objects;

/** Append-only JDBC implementation of {@link AuditRepository}. */
public final class JdbcAuditRepository implements AuditRepository {

    private final Database database;

    public JdbcAuditRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public void insert(Integer userId, String username, String action,
                       String entity, Integer entityId, String details) {
        String sql = "INSERT INTO audit_log (user_id, username, action, entity, entity_id, details) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            if (userId == null) {
                statement.setNull(1, Types.INTEGER);
            } else {
                statement.setInt(1, userId);
            }
            statement.setString(2, username);
            statement.setString(3, action);
            statement.setString(4, entity);
            if (entityId == null) {
                statement.setNull(5, Types.INTEGER);
            } else {
                statement.setInt(5, entityId);
            }
            statement.setString(6, details);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("Could not write the audit entry for " + action, e);
        }
    }
}
