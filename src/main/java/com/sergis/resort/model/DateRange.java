package com.sergis.resort.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * A half-open stay interval {@code [start, end)}: a guest leaving on the 5th does not
 * block another arriving on the 5th.
 */
public record DateRange(LocalDate start, LocalDate end) {

    public DateRange {
        if (start == null || end == null) {
            throw new IllegalArgumentException("A date range needs a start and an end");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("The end date must be after the start date");
        }
    }

    public boolean overlaps(DateRange other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    public long nights() {
        return ChronoUnit.DAYS.between(start, end);
    }
}
