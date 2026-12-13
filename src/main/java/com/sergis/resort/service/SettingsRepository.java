package com.sergis.resort.service;

import java.math.BigDecimal;
import java.time.LocalTime;

/** Access to the settings key/value table. */
public interface SettingsRepository {

    /** The discount percentage a Front Desk user may apply; 10 when unset. */
    int frontDeskMaxDiscountPercent();

    /** Tax percentage added after the discount and service charge; 0 when unset. */
    BigDecimal taxPercent();

    /** Service charge percentage on the discounted room total; 0 when unset. */
    BigDecimal serviceChargePercent();

    /** Idle minutes before the desktop locks itself; 0 disables the lock. */
    int desktopIdleMinutes();

    /** Standard arrival time offered for a new booking; 14:00 when unset. */
    LocalTime checkInTime();

    /** Standard departure time offered for a new booking; 12:00 when unset. */
    LocalTime checkOutTime();

    /** Hours before check-in after which the website refuses a guest cancellation. */
    int onlineCancelHours();

    /** Secret in the website calendar feed URL; blank when the feed is unconfigured. */
    String icalToken();

    /** Inserts or replaces one setting. Callers validate the value first. */
    void update(String key, String value);
}
