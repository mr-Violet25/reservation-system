package com.sergis.resort.repo;

import com.sergis.resort.service.TermsRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;

/** Per-user terms acceptance rows, keyed by account and terms version. */
public final class JdbcTermsRepository implements TermsRepository {

    private final Database database;

    public JdbcTermsRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<LocalDateTime> acceptedAt(int userId, String version) {
        return database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT accepted_at FROM user_terms_acceptance "
                            + "WHERE user_id = ? AND terms_version = ?")) {
                statement.setInt(1, userId);
                statement.setString(2, version);
                try (ResultSet rows = statement.executeQuery()) {
                    if (!rows.next()) {
                        return Optional.empty();
                    }
                    Timestamp at = rows.getTimestamp("accepted_at");
                    return at == null ? Optional.empty() : Optional.of(at.toLocalDateTime());
                }
            }
        });
    }

    @Override
    public void record(int userId, String version, LocalDateTime at) {
        database.withConnection(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO user_terms_acceptance (user_id, terms_version, accepted_at) "
                            + "VALUES (?, ?, ?) "
                            + "ON DUPLICATE KEY UPDATE accepted_at = VALUES(accepted_at)")) {
                statement.setInt(1, userId);
                statement.setString(2, version);
                statement.setTimestamp(3, Timestamp.valueOf(at));
                statement.executeUpdate();
                return null;
            }
        });
    }
}
