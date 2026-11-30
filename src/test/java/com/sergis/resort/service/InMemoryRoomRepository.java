package com.sergis.resort.service;

import com.sergis.resort.model.Room;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** In-memory {@link RoomRepository}; {@code lock} is a no-op because tests are single-threaded. */
final class InMemoryRoomRepository implements RoomRepository {

    private final Map<Integer, Room> rooms = new LinkedHashMap<>();
    private int nextId = 1;

    Room seed(String name, String type, int capacity, String rate) {
        int id = nextId++;
        Room room = new Room(id, name, type, capacity, new BigDecimal(rate), true);
        rooms.put(id, room);
        return room;
    }

    @Override
    public Optional<Room> findById(int id) {
        return Optional.ofNullable(rooms.get(id));
    }

    @Override
    public List<Room> findAll() {
        List<Room> result = new ArrayList<>(rooms.values());
        result.sort(Comparator.comparing(Room::active).reversed().thenComparing(Room::name));
        return result;
    }

    @Override
    public List<Room> findActive() {
        return rooms.values().stream().filter(Room::active).toList();
    }

    @Override
    public int countActive() {
        return (int) rooms.values().stream().filter(Room::active).count();
    }

    @Override
    public boolean nameTaken(String name, Integer exceptId) {
        return rooms.values().stream()
                .anyMatch(room -> room.name().equalsIgnoreCase(name)
                        && (exceptId == null || room.id() != exceptId));
    }

    @Override
    public int insert(String name, String type, int capacity, BigDecimal ratePerNight) {
        int id = nextId++;
        rooms.put(id, new Room(id, name, type, capacity, ratePerNight, true));
        return id;
    }

    @Override
    public void update(int id, String name, String type, int capacity, BigDecimal ratePerNight) {
        rooms.put(id, new Room(id, name, type, capacity, ratePerNight, rooms.get(id).active()));
    }

    @Override
    public void setActive(int id, boolean active) {
        Room room = rooms.get(id);
        rooms.put(id, new Room(room.id(), room.name(), room.type(), room.capacity(),
                room.ratePerNight(), active));
    }

    @Override
    public void lock(int id) {
        // Single-threaded tests do not need row locking.
    }
}
