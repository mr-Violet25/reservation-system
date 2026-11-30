package com.sergis.resort.service;

import java.time.LocalDate;
import java.util.List;

/**
 * Everything the front desk needs for one day: who arrives, who leaves, who is in house,
 * and how many rooms are still free tonight.
 */
public record TodaySnapshot(
        LocalDate date,
        List<ReservationListItem> arrivals,
        List<ReservationListItem> departures,
        List<ReservationListItem> inHouse,
        int roomsAvailableTonight) {
}
