package com.sergis.resort.service;

import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Reads and changes the settings that drive money, the website's cancellation window and the
 * desktop's safety net. Only a Manager ({@code MANAGE_SETTINGS}) may change them, and every
 * changed key is audited.
 */
public final class SettingsService {

    public static final String SETTINGS_UPDATED = "SETTINGS_UPDATED";
    public static final String ICAL_TOKEN_ROTATED = "ICAL_TOKEN_ROTATED";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    private final SettingsRepository settings;
    private final AuditService audit;

    public SettingsService(SettingsRepository settings, AuditService audit) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    public SystemSettings load(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_SETTINGS);
        return current();
    }

    /** Validates, stores only what changed, and audits one line per changed setting. */
    public SystemSettings save(User actor, SystemSettings next)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_SETTINGS);
        Objects.requireNonNull(next, "next");

        SystemSettings current = current();
        BigDecimal tax = percent(next.taxPercent(), "Tax");
        BigDecimal serviceCharge = percent(next.serviceChargePercent(), "Service charge");
        int cancelHours = range(next.onlineCancelHours(), 0, 720,
                "Online cancellation window");
        int idleMinutes = range(next.desktopIdleMinutes(), 0, 240, "Idle lock-out");
        int discount = range(next.frontDeskMaxDiscountPercent(), 0, 100,
                "Front desk discount limit");
        LocalTime checkIn = time(next.checkInTime(), "Check-in time");
        LocalTime checkOut = time(next.checkOutTime(), "Check-out time");

        List<String> changes = new ArrayList<>();
        if (tax.compareTo(current.taxPercent()) != 0) {
            settings.update("tax_percent", tax.toPlainString());
            changes.add("tax_percent " + current.taxPercent().toPlainString()
                    + " -> " + tax.toPlainString());
        }
        if (serviceCharge.compareTo(current.serviceChargePercent()) != 0) {
            settings.update("service_charge_percent", serviceCharge.toPlainString());
            changes.add("service_charge_percent " + current.serviceChargePercent().toPlainString()
                    + " -> " + serviceCharge.toPlainString());
        }
        if (cancelHours != current.onlineCancelHours()) {
            settings.update("online_cancel_hours", String.valueOf(cancelHours));
            changes.add("online_cancel_hours " + current.onlineCancelHours()
                    + " -> " + cancelHours);
        }
        if (idleMinutes != current.desktopIdleMinutes()) {
            settings.update("desktop_idle_minutes", String.valueOf(idleMinutes));
            changes.add("desktop_idle_minutes " + current.desktopIdleMinutes()
                    + " -> " + idleMinutes);
        }
        if (discount != current.frontDeskMaxDiscountPercent()) {
            settings.update("front_desk_max_discount_percent", String.valueOf(discount));
            changes.add("front_desk_max_discount_percent "
                    + current.frontDeskMaxDiscountPercent() + " -> " + discount);
        }
        if (!checkIn.equals(current.checkInTime())) {
            settings.update("check_in_time", checkIn.format(TIME_FORMAT));
            changes.add("check_in_time " + current.checkInTime().format(TIME_FORMAT)
                    + " -> " + checkIn.format(TIME_FORMAT));
        }
        if (!checkOut.equals(current.checkOutTime())) {
            settings.update("check_out_time", checkOut.format(TIME_FORMAT));
            changes.add("check_out_time " + current.checkOutTime().format(TIME_FORMAT)
                    + " -> " + checkOut.format(TIME_FORMAT));
        }
        if (!changes.isEmpty()) {
            audit.record(actor, SETTINGS_UPDATED, "SETTINGS", null, String.join("; ", changes));
        }
        return current();
    }

    /** Replaces the calendar secret. Old subscription URLs stop working immediately. */
    public String rotateCalendarToken(User actor) throws AccessDeniedException {
        Authz.require(actor, Permission.MANAGE_SETTINGS);
        String token = newToken();
        settings.update("ical_token", token);
        audit.record(actor, ICAL_TOKEN_ROTATED, "SETTINGS", null,
                "Calendar feed token replaced; previous URLs were revoked");
        return token;
    }

    private SystemSettings current() {
        return new SystemSettings(
                settings.taxPercent(),
                settings.serviceChargePercent(),
                settings.onlineCancelHours(),
                settings.desktopIdleMinutes(),
                settings.frontDeskMaxDiscountPercent(),
                settings.icalToken(),
                settings.checkInTime(),
                settings.checkOutTime());
    }

    private static LocalTime time(LocalTime value, String label) throws BookingException {
        if (value == null) {
            throw new BookingException(label + " is required.");
        }
        return value.withSecond(0).withNano(0);
    }

    private static BigDecimal percent(BigDecimal value, String label) throws BookingException {
        if (value == null) {
            throw new BookingException(label + " is required.");
        }
        BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
        if (scaled.signum() < 0 || scaled.compareTo(new BigDecimal("100")) > 0) {
            throw new BookingException(label + " must be between 0 and 100 percent.");
        }
        return scaled;
    }

    private static int range(int value, int min, int max, String label) throws BookingException {
        if (value < min || value > max) {
            throw new BookingException(label + " must be between " + min + " and " + max + ".");
        }
        return value;
    }

    private static String newToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        StringBuilder text = new StringBuilder(32);
        for (byte b : bytes) {
            text.append(String.format("%02x", b));
        }
        return text.toString();
    }
}
