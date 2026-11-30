package com.sergis.resort.service;

import com.sergis.resort.model.ReservationStatus;

import java.math.BigDecimal;
import java.util.Map;

/**
 * One date-range report.
 *
 * @param occupancyPercent  occupied room-nights divided by available room-nights
 * @param revenueByRoomType total of reservations in the range, grouped by room type
 * @param countsByStatus    number of reservations in the range, per status
 * @param cancellations     number of cancelled reservations in the range
 */
public record ReportSummary(
        BigDecimal occupancyPercent,
        Map<String, BigDecimal> revenueByRoomType,
        Map<ReservationStatus, Integer> countsByStatus,
        int cancellations,
        int reservationCount) {
}
