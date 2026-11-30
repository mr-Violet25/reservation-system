package com.sergis.resort.service;

import com.sergis.resort.model.Room;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/** Persistence for rooms. Implemented by the JDBC layer, faked in tests. */
public interface RoomRepository {

    Optional<Room> findById(int id);

    /** All rooms, active first, then by name. */
    List<Room> findAll();

    List<Room> findActive();

    int countActive();

    /** @param exceptId a room that may keep the name, or null */
    boolean nameTaken(String name, Integer exceptId);

    int insert(String name, String type, int capacity, BigDecimal ratePerNight);

    void update(int id, String name, String type, int capacity, BigDecimal ratePerNight);

    void setActive(int id, boolean active);

    /**
     * Locks the room row until the current transaction ends, serialising two bookings that
     * target the same room so only one of them can pass the overlap re-check.
     */
    void lock(int id);
}
