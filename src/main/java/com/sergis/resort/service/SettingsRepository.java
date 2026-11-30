package com.sergis.resort.service;

/** Read access to the settings key/value table. */
public interface SettingsRepository {

    /** The discount percentage a Front Desk user may apply; 10 when unset. */
    int frontDeskMaxDiscountPercent();
}
