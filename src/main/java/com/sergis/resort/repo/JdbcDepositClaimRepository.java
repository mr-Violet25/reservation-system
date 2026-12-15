package com.sergis.resort.repo;

import com.sergis.resort.model.DepositClaim;
import com.sergis.resort.model.InstallmentType;
import com.sergis.resort.model.PaymentMethod;
import com.sergis.resort.service.DepositClaimRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** JDBC implementation of {@link DepositClaimRepository}. */
public final class JdbcDepositClaimRepository implements DepositClaimRepository {

    private static final String SELECT_WITH_PROOF = "SELECT c.id, c.reservation_id, g.full_name AS guest_name, "
            + "r.name AS room_name, c.amount, c.method, c.reference, c.proof, c.installment_type, "
            + "c.installment_months, c.created_at, c.status "
            + "FROM deposit_claims c "
            + "JOIN reservations res ON res.id = c.reservation_id "
            + "JOIN guests g ON g.id = res.guest_id "
            + "JOIN rooms r ON r.id = res.room_id ";

    private static final String SELECT_WITHOUT_PROOF = "SELECT c.id, c.reservation_id, g.full_name AS guest_name, "
            + "r.name AS room_name, c.amount, c.method, c.reference, c.installment_type, "
            + "c.installment_months, c.created_at, c.status "
            + "FROM deposit_claims c "
            + "JOIN reservations res ON res.id = c.reservation_id "
            + "JOIN guests g ON g.id = res.guest_id "
            + "JOIN rooms r ON r.id = res.room_id ";

    private static final String SELECT_CORE = "SELECT c.id, c.reservation_id, g.full_name AS guest_name, "
            + "r.name AS room_name, c.amount, c.method, c.reference, c.created_at, c.status "
            + "FROM deposit_claims c "
            + "JOIN reservations res ON res.id = c.reservation_id "
            + "JOIN guests g ON g.id = res.guest_id "
            + "JOIN rooms r ON r.id = res.room_id ";

    private final Database database;

    public JdbcDepositClaimRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public List<DepositClaim> pending() {
        List<DepositClaim> result = new ArrayList<>();
        try {
            database.withConnection(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        SELECT_WITH_PROOF + "WHERE c.status = 'PENDING' ORDER BY c.created_at");
                     ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(toClaim(rs, true));
                    }
                    return null;
                }
            });
        } catch (DataAccessException e) {
            if (!isMissingOptionalColumn(e)) {
                throw e;
            }
            database.withConnection(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        SELECT_CORE + "WHERE c.status = 'PENDING' ORDER BY c.created_at");
                     ResultSet rs = statement.executeQuery()) {
                    while (rs.next()) {
                        result.add(toClaim(rs, false));
                    }
                    return null;
                }
            });
        }
        return result;
    }

    @Override
    public Optional<DepositClaim> findPending(int id) {
        try {
            return database.withConnection(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        SELECT_WITH_PROOF + "WHERE c.id = ? AND c.status = 'PENDING'")) {
                    statement.setInt(1, id);
                    try (ResultSet rs = statement.executeQuery()) {
                        return rs.next() ? Optional.of(toClaim(rs, true)) : Optional.empty();
                    }
                }
            });
        } catch (DataAccessException e) {
            if (!isMissingOptionalColumn(e)) {
                throw e;
            }
            return database.withConnection(connection -> {
                try (PreparedStatement statement = connection.prepareStatement(
                        SELECT_CORE + "WHERE c.id = ? AND c.status = 'PENDING'")) {
                    statement.setInt(1, id);
                    try (ResultSet rs = statement.executeQuery()) {
                        return rs.next() ? Optional.of(toClaim(rs, false)) : Optional.empty();
                    }
                }
            });
        }
    }

    @Override
    public int markAccepted(int id, int reviewedBy) {
        return update(id, reviewedBy, "ACCEPTED");
    }

    @Override
    public int markRejected(int id, int reviewedBy) {
        return update(id, reviewedBy, "REJECTED");
    }

    private int update(int id, int reviewedBy, String status) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE deposit_claims SET status = ?, reviewed_by = ?, "
                            + "reviewed_at = CURRENT_TIMESTAMP "
                            + "WHERE id = ? AND status = 'PENDING'")) {
                statement.setString(1, status);
                statement.setInt(2, reviewedBy);
                statement.setInt(3, id);
                return statement.executeUpdate();
            }
        });
    }

    private static DepositClaim toClaim(ResultSet rs, boolean withProof) throws SQLException {
        String installmentRaw = null;
        try {
            installmentRaw = rs.getString("installment_type");
        } catch (SQLException ignored) {
            installmentRaw = null;
        }
        InstallmentType installmentType = null;
        if (installmentRaw != null && !installmentRaw.isBlank()) {
            try {
                installmentType = InstallmentType.valueOf(installmentRaw);
            } catch (IllegalArgumentException ignored) {
                installmentType = null;
            }
        }
        Integer installmentMonths = null;
        try {
            int months = rs.getInt("installment_months");
            if (!rs.wasNull()) {
                installmentMonths = months;
            }
        } catch (SQLException ignored) {
            installmentMonths = null;
        }
        return new DepositClaim(
                rs.getInt("id"),
                rs.getInt("reservation_id"),
                rs.getString("guest_name"),
                rs.getString("room_name"),
                rs.getBigDecimal("amount"),
                PaymentMethod.valueOf(rs.getString("method")),
                rs.getString("reference"),
                withProof ? rs.getString("proof") : null,
                rs.getTimestamp("created_at") == null
                        ? null : rs.getTimestamp("created_at").toLocalDateTime(),
                installmentType,
                installmentMonths);
    }

    private static boolean isMissingOptionalColumn(DataAccessException e) {
        Throwable cause = e.getCause();
        String message = cause == null ? e.getMessage() : cause.getMessage();
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase();
        return lower.contains("unknown column");
    }
}
