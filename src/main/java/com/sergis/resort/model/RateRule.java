package com.sergis.resort.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * A seasonal, holiday or promotional adjustment to a room's nightly rate.
 *
 * <p>{@code roomId == null} applies the rule to every room. A rule for one room beats an
 * all-rooms rule; among rules of the same scope the latest start date wins. The adjustment
 * is a percentage, so +15 is a 15% peak surcharge and -10 a 10% promo.
 */
public record RateRule(
        int id,
        String name,
        Integer roomId,
        String roomName,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal adjustmentPercent,
        boolean active) {

    public boolean appliesTo(int candidateRoomId) {
        return roomId == null || roomId == candidateRoomId;
    }

    public String scopeLabel() {
        return roomId == null ? "All rooms" : roomName;
    }

    public String adjustmentLabel() {
        String sign = adjustmentPercent.signum() >= 0 ? "+" : "";
        return sign + adjustmentPercent.stripTrailingZeros().toPlainString() + "%";
    }
}
