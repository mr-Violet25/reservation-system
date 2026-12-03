package com.sergis.resort.service;

import com.sergis.resort.model.RateRule;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Persistence for seasonal and promotional rate adjustments. */
public interface RateRuleRepository {

    /**
     * Active rules that could price a night of {@code [from, to)} for the room: its own
     * rules plus all-rooms rules. Ordered from most specific to least, so callers can take
     * the first match per night.
     */
    List<RateRule> activeForRange(Integer roomId, LocalDate from, LocalDate to);

    List<RateRule> all();

    int insert(String name, Integer roomId, LocalDate from, LocalDate to,
               BigDecimal adjustmentPercent);

    void setActive(int id, boolean active);

    void delete(int id);
}
