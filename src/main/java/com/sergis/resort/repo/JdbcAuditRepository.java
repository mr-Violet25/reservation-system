package com.sergis.resort.repo;

import com.sergis.resort.model.AuditEntry;
import com.sergis.resort.service.AuditRepository;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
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
                return null;
            }
        });
    }

    @Override
    public List<AuditEntry> page(LocalDate from, LocalDate to, String username, String action,
                                 int offset, int limit) {
        StringBuilder sql = new StringBuilder(
                "SELECT id, at, user_id, username, action, entity, entity_id, details "
                        + "FROM audit_log WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        appendFilters(sql, parameters, from, to, username, action);
        sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
        parameters.add(limit);
        parameters.add(offset);

        List<AuditEntry> entries = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
                bind(statement, parameters);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        entries.add(toEntry(rs));
                    }
                }
                return null;
            }
        });
        return entries;
    }

    @Override
    public int count(LocalDate from, LocalDate to, String username, String action) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM audit_log WHERE 1 = 1");
        List<Object> parameters = new ArrayList<>();
        appendFilters(sql, parameters, from, to, username, action);

        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql.toString())) {
                bind(statement, parameters);
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1);
                }
            }
        });
    }

    private static void appendFilters(StringBuilder sql, List<Object> parameters,
                                      LocalDate from, LocalDate to, String username, String action) {
        if (from != null) {
            sql.append(" AND at >= ?");
            parameters.add(java.sql.Timestamp.valueOf(from.atStartOfDay()));
        }
        if (to != null) {
            sql.append(" AND at < ?");
            parameters.add(java.sql.Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        if (username != null) {
            sql.append(" AND username LIKE ?");
            parameters.add("%" + username + "%");
        }
        if (action != null) {
            sql.append(" AND action LIKE ?");
            parameters.add("%" + action + "%");
        }
    }

    private static void bind(PreparedStatement statement, List<Object> parameters) throws java.sql.SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            statement.setObject(i + 1, parameters.get(i));
        }
    }

    private static AuditEntry toEntry(ResultSet rs) throws java.sql.SQLException {
        int userId = rs.getInt("user_id");
        Integer nullableUserId = rs.wasNull() ? null : userId;
        int entityId = rs.getInt("entity_id");
        Integer nullableEntityId = rs.wasNull() ? null : entityId;
        LocalDateTime at = rs.getTimestamp("at").toLocalDateTime();
        return new AuditEntry(rs.getLong("id"), at, nullableUserId, rs.getString("username"),
                rs.getString("action"), rs.getString("entity"), nullableEntityId,
                rs.getString("details"));
    }
}
