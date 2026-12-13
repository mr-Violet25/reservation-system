package com.sergis.resort.service;

import com.sergis.resort.model.Role;
import com.sergis.resort.model.User;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory {@link UserRepository} so service rules are tested without MySQL. */
final class InMemoryUserRepository implements UserRepository {

    private final Map<Integer, User> users = new LinkedHashMap<>();
    private final Map<Integer, String> passwordHashes = new LinkedHashMap<>();
    private int nextId = 1;
    /** Test hook: simulates a race where the active-admin count changed under the service. */
    private int forcedActiveManagerCount = -1;

    User seed(String username, String fullName, Role role, boolean active) {
        return seed(username, fullName, role, active, "seeded-hash");
    }

    User seed(String username, String fullName, Role role, boolean active, String passwordHash) {
        int id = nextId++;
        User user = new User(id, username, fullName, role, active, LocalDateTime.now(), null);
        users.put(id, user);
        passwordHashes.put(id, passwordHash);
        return user;
    }

    @Override
    public Optional<UserCredentials> findCredentialsByUsername(String username) {
        return users.values().stream()
                .filter(user -> user.username().equals(username))
                .findFirst()
                .map(user -> new UserCredentials(user, passwordHashes.get(user.id())));
    }

    @Override
    public Optional<User> findById(int id) {
        return Optional.ofNullable(users.get(id));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return users.values().stream().filter(user -> user.username().equals(username)).findFirst();
    }

    @Override
    public List<User> findAll() {
        List<User> result = new ArrayList<>(users.values());
        result.sort(Comparator.comparing(User::active).reversed().thenComparing(User::username));
        return result;
    }

    @Override
    public int countAll() {
        return users.size();
    }

    void forceActiveManagerCount(int count) {
        this.forcedActiveManagerCount = count;
    }

    @Override
    public int countActiveManagers() {
        if (forcedActiveManagerCount >= 0) {
            return forcedActiveManagerCount;
        }
        return (int) users.values().stream()
                .filter(user -> user.active() && user.role() == Role.MANAGER)
                .count();
    }

    @Override
    public int insert(String username, String fullName, String passwordHash, Role role) {
        int id = nextId++;
        users.put(id, new User(id, username, fullName, role, true, LocalDateTime.now(), null));
        passwordHashes.put(id, passwordHash);
        return id;
    }

    @Override
    public void updateProfile(int id, String fullName, Role role) {
        User current = users.get(id);
        users.put(id, new User(current.id(), current.username(), fullName, role, current.active(),
                current.createdAt(), current.lastLogin()));
    }

    @Override
    public void updatePasswordHash(int id, String passwordHash) {
        passwordHashes.put(id, passwordHash);
    }

    @Override
    public void setActive(int id, boolean active) {
        User current = users.get(id);
        users.put(id, new User(current.id(), current.username(), current.fullName(), current.role(),
                active, current.createdAt(), current.lastLogin()));
    }

    @Override
    public void touchLastLogin(int id, LocalDateTime at) {
        User current = users.get(id);
        if (current != null) {
            users.put(id, new User(current.id(), current.username(), current.fullName(), current.role(),
                    current.active(), current.createdAt(), at));
        }
    }
}
