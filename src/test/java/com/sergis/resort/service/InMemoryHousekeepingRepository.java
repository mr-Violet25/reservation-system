package com.sergis.resort.service;

import com.sergis.resort.model.HousekeepingStatus;

import java.util.LinkedHashMap;
import java.util.Map;

/** In-memory {@link HousekeepingRepository}. */
final class InMemoryHousekeepingRepository implements HousekeepingRepository {

    private final Map<Integer, HousekeepingStatus> statuses = new LinkedHashMap<>();

    @Override
    public Map<Integer, HousekeepingStatus> all() {
        return new LinkedHashMap<>(statuses);
    }

    @Override
    public void set(int roomId, HousekeepingStatus status, Integer updatedBy) {
        statuses.put(roomId, status);
    }
}
