package com.sergis.resort.service;

import com.sergis.resort.model.ReservationStatus;

import java.math.BigDecimal;
import java.util.Map;

/**
 * One date-range report.
 *
 * @param occupancyPercent  occupied room-nights divided by available room-nights
 * @param adr               average daily rate: room revenue ÷ room-nights sold
 * @param revpar            revenue per available room: room revenue ÷ available room-nights
 * @param roomNightsSold    occupied room-nights in the range
 * @param roomRevenue       room total after discount, before service charge and tax
 * @param serviceChargeCollected service charges on stays in the range
 * @param taxCollected      taxes on stays in the range
 * @param revenueByRoomType total payable, grouped by room type
 * @param revenueBySource   total payable, grouped by booking source (FRONT_DESK/ONLINE)
 * @param countsByStatus    number of reservations in the range, per status
 * @param cancellations     number of cancelled reservations in the range
 */
public record ReportSummary(
        BigDecimal occupancyPercent,
        BigDecimal adr,
        BigDecimal revpar,
        int roomNightsSold,
        BigDecimal roomRevenue,
        BigDecimal serviceChargeCollected,
        BigDecimal taxCollected,
        Map<String, BigDecimal> revenueByRoomType,
        Map<String, BigDecimal> revenueBySource,
        Map<ReservationStatus, Integer> countsByStatus,
        int cancellations,
        int reservationCount) {
}
