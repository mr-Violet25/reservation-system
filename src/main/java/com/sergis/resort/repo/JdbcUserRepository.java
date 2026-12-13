package com.sergis.resort.repo;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;
import com.sergis.resort.service.UserCredentials;
import com.sergis.resort.service.UserRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** JDBC implementation of {@link UserRepository}. SQL only, no business rules. */
public final class JdbcUserRepository implements UserRepository {

    private static final String COLUMNS =
            "id, username, full_name, role, active, created_at, last_login";

    private final Database database;

    public JdbcUserRepository(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<UserCredentials> findCredentialsByUsername(String username) {
        String sql = "SELECT " + COLUMNS + ", password_hash FROM users WHERE username = ?";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new UserCredentials(toUser(rs), rs.getString("password_hash")));
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not read the account for " + username, e);
        }
    }

    @Override
    public Optional<User> findById(int id) {
        return findOne("SELECT " + COLUMNS + " FROM users WHERE id = ?", id);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE username = ?";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(toUser(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not read the account for " + username, e);
        }
    }

    @Override
    public List<User> findAll() {
        String sql = "SELECT " + COLUMNS + " FROM users ORDER BY active DESC, username";
        List<User> result = new ArrayList<>();
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                result.add(toUser(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new DataAccessException("Could not list users", e);
        }
    }

    @Override
    public int countAll() {
        return scalarCount("SELECT COUNT(*) FROM users");
    }

    @Override
    public int countActiveManagers() {
        return scalarCount("SELECT COUNT(*) FROM users WHERE role = 'MANAGER' AND active = TRUE");
    }

    @Override
    public int insert(String username, String fullName, String passwordHash, Role role) {
        String sql = "INSERT INTO users (username, full_name, password_hash, role) VALUES (?, ?, ?, ?)";
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, username);
            statement.setString(2, fullName);
            statement.setString(3, passwordHash);
            statement.setString(4, role.name());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new DataAccessException("The database did not return an id for the new user", null);
                }
                return keys.getInt(1);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not create the account for " + username, e);
        }
    }

    @Override
    public void updateProfile(int id, String fullName, Role role) {
        String sql = "UPDATE users SET full_name = ?, role = ? WHERE id = ?";
        update(sql, statement -> {
            statement.setString(1, fullName);
            statement.setString(2, role.name());
            statement.setInt(3, id);
        }, "Could not update user " + id);
    }

    @Override
    public void updatePasswordHash(int id, String passwordHash) {
        String sql = "UPDATE users SET password_hash = ? WHERE id = ?";
        update(sql, statement -> {
            statement.setString(1, passwordHash);
            statement.setInt(2, id);
        }, "Could not change the password for user " + id);
    }

    @Override
    public void setActive(int id, boolean active) {
        String sql = "UPDATE users SET active = ? WHERE id = ?";
        update(sql, statement -> {
            statement.setBoolean(1, active);
            statement.setInt(2, id);
        }, "Could not change the active flag for user " + id);
    }

    @Override
    public void touchLastLogin(int id, LocalDateTime at) {
        String sql = "UPDATE users SET last_login = ? WHERE id = ?";
        update(sql, statement -> {
            statement.setTimestamp(1, Timestamp.valueOf(at));
            statement.setInt(2, id);
        }, "Could not record the last login for user " + id);
    }

    private Optional<User> findOne(String sql, int id) {
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? Optional.of(toUser(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataAccessException("Could not read user " + id, e);
        }
    }

    private int scalarCount(String sql) {
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rs = statement.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DataAccessException("Could not count users", e);
        }
    }

    private void update(String sql, StatementBinder binder, String failureMessage) {
        try (Connection connection = database.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException(failureMessage, e);
        }
    }

    private static User toUser(ResultSet rs) throws SQLException {
        return new User(
                rs.getInt("id"),
                rs.getString("username"),
                rs.getString("full_name"),
                Role.valueOf(rs.getString("role")),
                rs.getBoolean("active"),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("last_login")));
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
