package com.sergis.resort.repo;

import com.sergis.resort.model.Payment;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.service.PaymentRepository;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Append-only JDBC implementation of {@link PaymentRepository}. */
public final class JdbcPaymentRepository implements PaymentRepository {

    private static final String COLUMNS =
            "id, reservation_id, amount, method, reference, note, paid_at, received_by";

    private final Database database;

    public JdbcPaymentRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public int insert(int reservationId, BigDecimal amount, PaymentMethod method,
                      String reference, String note, int receivedBy) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO payments (reservation_id, amount, method, reference, note, received_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setInt(1, reservationId);
                statement.setBigDecimal(2, amount);
                statement.setString(3, method.name());
                if (reference == null) {
                    statement.setNull(4, Types.VARCHAR);
                } else {
                    statement.setString(4, reference);
                }
                if (note == null) {
                    statement.setNull(5, Types.VARCHAR);
                } else {
                    statement.setString(5, note);
                }
                statement.setInt(6, receivedBy);
                statement.executeUpdate();
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException("The database did not return an id for the payment", null);
                    }
                    return keys.getInt(1);
                }
            }
        });
    }

    @Override
    public List<Payment> listForReservation(int reservationId) {
        List<Payment> result = new ArrayList<>();
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT " + COLUMNS + " FROM payments WHERE reservation_id = ? "
                            + "ORDER BY paid_at DESC, id DESC")) {
                statement.setInt(1, reservationId);
                try (ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(toPayment(rs));
                    }
                }
                return null;
            }
        });
        return result;
    }

    @Override
    public BigDecimal sumForReservation(int reservationId) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COALESCE(SUM(amount), 0) FROM payments WHERE reservation_id = ?")) {
                statement.setInt(1, reservationId);
                try (ResultSet rs = statement.executeQuery()) {
                    rs.next();
                    return rs.getBigDecimal(1);
                }
            }
        });
    }

    @Override
    public boolean existsByReference(PaymentMethod method, String reference) {
        if (reference == null || reference.isBlank()) {
            return false;
        }
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM payments WHERE method = ? AND reference = ? LIMIT 1")) {
                statement.setString(1, method.name());
                statement.setString(2, reference);
                try (ResultSet rs = statement.executeQuery()) {
                    return rs.next();
                }
            }
        });
    }

    private static Payment toPayment(ResultSet rs) throws SQLException {
        Timestamp paidAt = rs.getTimestamp("paid_at");
        return new Payment(
                rs.getInt("id"),
                rs.getInt("reservation_id"),
                rs.getBigDecimal("amount"),
                PaymentMethod.valueOf(rs.getString("method")),
                rs.getString("reference"),
                rs.getString("note"),
                paidAt == null ? null : paidAt.toLocalDateTime(),
                rs.getInt("received_by"));
    }
}
