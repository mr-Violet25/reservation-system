package com.sergis.resort.service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Money figures for a report range, split so the manager can see what was room revenue and
 * what was collected on behalf of the government or as a service charge.
 *
 * @param netRoomRevenue       room total after discount and before service charge/tax
 * @param serviceChargeCollected service charges on stays in the range
 * @param taxCollected         taxes on stays in the range
 * @param revenueBySource      total payable, grouped by booking_source
 */
public record ReportTotals(
        BigDecimal netRoomRevenue,
        BigDecimal serviceChargeCollected,
        BigDecimal taxCollected,
        Map<String, BigDecimal> revenueBySource) {
}
