package com.sergis.resort.repo;

import com.sergis.resort.model.RateRule;
import com.sergis.resort.service.RateRuleRepository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** JDBC implementation of {@link RateRuleRepository}. */
public final class JdbcRateRuleRepository implements RateRuleRepository {

    private static final String SELECT = "SELECT rr.id, rr.name, rr.room_id, r.name AS room_name, "
            + "rr.start_date, rr.end_date, rr.adjustment_percent, rr.active "
            + "FROM rate_rules rr LEFT JOIN rooms r ON r.id = rr.room_id ";

    // Most specific first, then the latest start date, then the newest row: the same
    // precedence the service applies per night.
    private static final String ORDER = " ORDER BY (rr.room_id IS NULL), rr.start_date DESC, rr.id DESC";

    private final Database database;

    public JdbcRateRuleRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public List<RateRule> activeForRange(Integer roomId, LocalDate from, LocalDate to) {
        String sql = SELECT + "WHERE rr.active = TRUE AND rr.start_date < ? AND rr.end_date > ? "
                + "AND (rr.room_id IS NULL OR rr.room_id = ?)" + ORDER;
        return query(sql, List.of(Date.valueOf(to), Date.valueOf(from), roomId));
    }

    @Override
    public List<RateRule> all() {
        return query(SELECT + "ORDER BY rr.start_date DESC, rr.id DESC", List.of());
    }

    @Override
    public int insert(String name, Integer roomId, LocalDate from, LocalDate to,
                      BigDecimal adjustmentPercent) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO rate_rules (name, room_id, start_date, end_date, "
                            + "adjustment_percent) VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, name);
                if (roomId == null) {
                    statement.setNull(2, java.sql.Types.INTEGER);
                } else {
                    statement.setInt(2, roomId);
                }
                statement.setDate(3, Date.valueOf(from));
                statement.setDate(4, Date.valueOf(to));
                statement.setBigDecimal(5, adjustmentPercent);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException(
                                "The database did not return an id for the rate rule", null);
                    }
                    return keys.getInt(1);
                }
            }
        });
    }

    @Override
    public void setActive(int id, boolean active) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE rate_rules SET active = ? WHERE id = ?")) {
                statement.setBoolean(1, active);
                statement.setInt(2, id);
                statement.executeUpdate();
                return null;
            }
        });
    }

    @Override
    public void delete(int id) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM rate_rules WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
                return null;
            }
        });
    }

    private List<RateRule> query(String sql, List<Object> parameters) {
        List<RateRule> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < parameters.size(); i++) {
                    Object value = parameters.get(i);
                    if (value instanceof Integer number) {
                        statement.setInt(i + 1, number);
                    } else {
                        statement.setObject(i + 1, value);
                    }
                }
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(toRule(rs));
                    }
                }
                return null;
            }
        });
        return result;
    }

    private static RateRule toRule(ResultSet rs) throws SQLException {
        int roomId = rs.getInt("room_id");
        Integer nullableRoomId = rs.wasNull() ? null : roomId;
        return new RateRule(
                rs.getInt("id"),
                rs.getString("name"),
                nullableRoomId,
                rs.getString("room_name"),
                rs.getDate("start_date").toLocalDate(),
                rs.getDate("end_date").toLocalDate(),
                rs.getBigDecimal("adjustment_percent"),
                rs.getBoolean("active"));
    }
}
