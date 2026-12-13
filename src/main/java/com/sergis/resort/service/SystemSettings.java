package com.sergis.resort.service;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * The values a Manager can change from the Settings screen. Prices already quoted keep the
 * amounts they were sold at; this only affects new quotes, new payments and new bookings.
 */
public record SystemSettings(
        BigDecimal taxPercent,
        BigDecimal serviceChargePercent,
        int onlineCancelHours,
        int desktopIdleMinutes,
        int frontDeskMaxDiscountPercent,
        String icalToken,
        LocalTime checkInTime,
        LocalTime checkOutTime) {
}
