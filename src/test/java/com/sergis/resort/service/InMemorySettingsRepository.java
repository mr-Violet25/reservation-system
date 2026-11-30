package com.sergis.resort.service;

/** In-memory {@link SettingsRepository} with a configurable front-desk discount limit. */
final class InMemorySettingsRepository implements SettingsRepository {

    private int frontDeskMaxDiscountPercent = 10;

    void setFrontDeskMaxDiscountPercent(int percent) {
        this.frontDeskMaxDiscountPercent = percent;
    }

    @Override
    public int frontDeskMaxDiscountPercent() {
        return frontDeskMaxDiscountPercent;
    }
}
