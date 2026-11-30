package com.sergis.resort.model;

/** Lifecycle state of a reservation. Transitions are enforced in the service layer. */
public enum ReservationStatus {

    CONFIRMED,
    CHECKED_IN,
    CHECKED_OUT,
    CANCELLED;

    /** Only confirmed and in-house stays make a room unavailable. */
    public boolean blocksRoom() {
        return this == CONFIRMED || this == CHECKED_IN;
    }
}
