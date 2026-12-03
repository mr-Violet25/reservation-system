package com.sergis.resort.service;

import java.math.BigDecimal;

/** In-memory {@link SettingsRepository} with configurable limits and charges. */
final class InMemorySettingsRepository implements SettingsRepository {

    private int frontDeskMaxDiscountPercent = 10;
    private BigDecimal taxPercent = BigDecimal.ZERO;
    private BigDecimal serviceChargePercent = BigDecimal.ZERO;
    private int desktopIdleMinutes = 10;
    private int onlineCancelHours = 24;
    private String icalToken = "token-1";
    private final java.util.Map<String, String> updates = new java.util.LinkedHashMap<>();

    void setFrontDeskMaxDiscountPercent(int percent) {
        this.frontDeskMaxDiscountPercent = percent;
    }

    void setTaxPercent(String percent) {
        this.taxPercent = new BigDecimal(percent);
    }

    void setServiceChargePercent(String percent) {
        this.serviceChargePercent = new BigDecimal(percent);
    }

    @Override
    public int frontDeskMaxDiscountPercent() {
        return frontDeskMaxDiscountPercent;
    }

    @Override
    public BigDecimal taxPercent() {
        return taxPercent;
    }

    @Override
    public BigDecimal serviceChargePercent() {
        return serviceChargePercent;
    }

    @Override
    public int desktopIdleMinutes() {
        return desktopIdleMinutes;
    }

    @Override
    public int onlineCancelHours() {
        return onlineCancelHours;
    }

    @Override
    public String icalToken() {
        return icalToken;
    }

    @Override
    public void update(String key, String value) {
        updates.put(key, value);
        switch (key) {
            case "tax_percent" -> taxPercent = new BigDecimal(value);
            case "service_charge_percent" -> serviceChargePercent = new BigDecimal(value);
            case "desktop_idle_minutes" -> desktopIdleMinutes = Integer.parseInt(value);
            case "online_cancel_hours" -> onlineCancelHours = Integer.parseInt(value);
            case "front_desk_max_discount_percent" ->
                    frontDeskMaxDiscountPercent = Integer.parseInt(value);
            case "ical_token" -> icalToken = value;
            default -> throw new IllegalArgumentException("Unexpected key " + key);
        }
    }

    java.util.Map<String, String> updates() {
        return updates;
    }
}
