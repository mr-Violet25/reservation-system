package com.sergis.resort.service;

import com.sergis.resort.model.RateRule;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** In-memory {@link RateRuleRepository} mirroring the SQL ordering. */
final class InMemoryRateRuleRepository implements RateRuleRepository {

    private final Map<Integer, RateRule> rules = new LinkedHashMap<>();
    private int nextId = 1;

    RateRule seed(String name, Integer roomId, String roomName, LocalDate from, LocalDate to,
                  String adjustment) {
        RateRule rule = new RateRule(nextId++, name, roomId, roomName, from, to,
                new BigDecimal(adjustment), true);
        rules.put(rule.id(), rule);
        return rule;
    }

    @Override
    public List<RateRule> activeForRange(Integer roomId, LocalDate from, LocalDate to) {
        List<RateRule> matches = new ArrayList<>();
        for (RateRule rule : rules.values()) {
            if (!rule.active() || !rule.endDate().isAfter(from) || !rule.startDate().isBefore(to)) {
                continue;
            }
            if (roomId != null && !rule.appliesTo(roomId)) {
                continue;
            }
            matches.add(rule);
        }
        matches.sort(Comparator
                .comparing((RateRule rule) -> rule.roomId() == null ? 1 : 0)
                .thenComparing(RateRule::startDate, Comparator.reverseOrder())
                .thenComparing(rule -> -rule.id()));
        return matches;
    }

    @Override
    public List<RateRule> all() {
        return new ArrayList<>(rules.values());
    }

    @Override
    public int insert(String name, Integer roomId, LocalDate from, LocalDate to,
                      BigDecimal adjustmentPercent) {
        RateRule rule = new RateRule(nextId++, name, roomId, roomId == null ? null : "Room " + roomId,
                from, to, adjustmentPercent, true);
        rules.put(rule.id(), rule);
        return rule.id();
    }

    @Override
    public void setActive(int id, boolean active) {
        RateRule rule = rules.get(id);
        if (rule != null) {
            rules.put(id, new RateRule(rule.id(), rule.name(), rule.roomId(), rule.roomName(),
                    rule.startDate(), rule.endDate(), rule.adjustmentPercent(), active));
        }
    }

    @Override
    public void delete(int id) {
        rules.remove(id);
    }
}
