package com.sergis.resort.model;

/** Lifecycle state of a reservation. Transitions are enforced in the service layer. */
public enum ReservationStatus {

    PENDING,
    CONFIRMED,
    CHECKED_IN,
    CHECKED_OUT,
    CANCELLED;

    /** Only pending, confirmed and in-house stays make a room unavailable. */
    public boolean blocksRoom() {
        return this == PENDING || this == CONFIRMED || this == CHECKED_IN;
    }
}
