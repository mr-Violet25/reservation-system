package com.sergis.resort.repo;

import com.sergis.resort.model.RoomBlock;
import com.sergis.resort.service.RoomBlockRepository;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** JDBC implementation of {@link RoomBlockRepository}. */
public final class JdbcRoomBlockRepository implements RoomBlockRepository {

    private static final String SELECT = "SELECT b.id, b.room_id, r.name AS room_name, "
            + "b.start_date, b.end_date, b.reason, b.created_at, u.full_name AS created_by "
            + "FROM room_blocks b "
            + "JOIN rooms r ON r.id = b.room_id "
            + "LEFT JOIN users u ON u.id = b.created_by ";

    private final Database database;

    public JdbcRoomBlockRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public List<RoomBlock> upcoming(LocalDate from) {
        return query(SELECT + "WHERE b.end_date > ? ORDER BY b.start_date, r.name",
                List.of(Date.valueOf(from)));
    }

    @Override
    public List<RoomBlock> forRoom(int roomId) {
        return query(SELECT + "WHERE b.room_id = ? AND b.end_date > CURDATE() "
                + "ORDER BY b.start_date", List.of(roomId));
    }

    @Override
    public boolean overlaps(int roomId, LocalDate from, LocalDate to) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM room_blocks "
                            + "WHERE room_id = ? AND start_date < ? AND end_date > ?")) {
                statement.setInt(1, roomId);
                statement.setDate(2, Date.valueOf(to));
                statement.setDate(3, Date.valueOf(from));
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getInt(1) > 0;
                }
            }
        });
    }

    @Override
    public int insert(int roomId, LocalDate from, LocalDate to, String reason,
                      Integer createdBy) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO room_blocks (room_id, start_date, end_date, reason, created_by) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setInt(1, roomId);
                statement.setDate(2, Date.valueOf(from));
                statement.setDate(3, Date.valueOf(to));
                statement.setString(4, reason);
                if (createdBy == null) {
                    statement.setNull(5, java.sql.Types.INTEGER);
                } else {
                    statement.setInt(5, createdBy);
                }
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException(
                                "The database did not return an id for the block", null);
                    }
                    return keys.getInt(1);
                }
            }
        });
    }

    @Override
    public void delete(int id) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM room_blocks WHERE id = ?")) {
                statement.setInt(1, id);
                statement.executeUpdate();
                return null;
            }
        });
    }

    private List<RoomBlock> query(String sql, List<Object> parameters) {
        List<RoomBlock> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                for (int i = 0; i < parameters.size(); i++) {
                    statement.setObject(i + 1, parameters.get(i));
                }
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(new RoomBlock(
                                rs.getInt("id"),
                                rs.getInt("room_id"),
                                rs.getString("room_name"),
                                rs.getDate("start_date").toLocalDate(),
                                rs.getDate("end_date").toLocalDate(),
                                rs.getString("reason"),
                                rs.getString("created_by"),
                                rs.getTimestamp("created_at") == null
                                        ? null : rs.getTimestamp("created_at").toLocalDateTime()));
                    }
                }
                return null;
            }
        });
        return result;
    }
}
