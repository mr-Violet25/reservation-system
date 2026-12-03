package com.sergis.resort.service;

import com.sergis.resort.model.HousekeepingStatus;

import java.util.Map;

/** Per-room housekeeping state, stored outside the rooms table. */
public interface HousekeepingRepository {

    /** Status for every room that has one; rooms missing from the map have never been set. */
    Map<Integer, HousekeepingStatus> all();

    void set(int roomId, HousekeepingStatus status, Integer updatedBy);
}
