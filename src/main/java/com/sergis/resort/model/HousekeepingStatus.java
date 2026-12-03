package com.sergis.resort.model;

/** Where a room is in the clean → inspect → ready cycle, or why it is unavailable. */
public enum HousekeepingStatus {

    CLEAN("Clean"),
    DIRTY("Needs cleaning"),
    INSPECTED("Inspected"),
    OUT_OF_ORDER("Out of order");

    private final String label;

    HousekeepingStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Unknown or missing values read as dirty, never as ready. */
    public static HousekeepingStatus fromDb(String value) {
        if (value == null) {
            return DIRTY;
        }
        try {
            return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return DIRTY;
        }
    }
}
