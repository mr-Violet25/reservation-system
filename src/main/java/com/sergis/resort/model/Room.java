package com.sergis.resort.model;

import java.math.BigDecimal;

/**
 * A bookable room or cottage.
 *
 * @param ratePerNight the current nightly rate; a reservation keeps the rate it was booked at
 */
public record Room(
        int id,
        String name,
        String type,
        int capacity,
        BigDecimal ratePerNight,
        boolean active) {
}
