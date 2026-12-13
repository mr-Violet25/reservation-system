package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Persistence for staff accounts. Implemented by the JDBC layer, faked in tests. */
public interface UserRepository {

    Optional<UserCredentials> findCredentialsByUsername(String username);

    Optional<User> findById(int id);

    Optional<User> findByUsername(String username);

    /** All accounts, active first, then by username. */
    List<User> findAll();

    int countAll();

    int countActiveManagers();

    /** @return the generated id */
    int insert(String username, String fullName, String passwordHash, Role role);

    void updateProfile(int id, String fullName, Role role);

    void updatePasswordHash(int id, String passwordHash);

    void setActive(int id, boolean active);

    void touchLastLogin(int id, LocalDateTime at);
}
