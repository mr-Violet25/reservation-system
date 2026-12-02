package com.sergis.resort.model;

/**
 * A single capability a role may hold. Services check these through
 * {@code Authz.require}; the UI uses them only to hide what the user cannot do.
 */
public enum Permission {
    VIEW_ROOMS,
    VIEW_GUESTS,
    VIEW_RESERVATIONS,
    VIEW_TODAY,
    VIEW_CALENDAR,
    MANAGE_GUESTS,
    CREATE_RESERVATION,
    EDIT_RESERVATION,
    CANCEL_RESERVATION,
    CHECK_IN_OUT,
    RECORD_PAYMENT,
    /** Apply a discount up to the configured front-desk limit. */
    DISCOUNT_LIMITED,
    /** Apply any discount from 0 to 100 percent. */
    DISCOUNT_ANY,
    REFUND_PAYMENT,
    MANAGE_ROOMS,
    VIEW_REPORTS,
    EXPORT_DATA,
    MANAGE_USERS,
    VIEW_AUDIT_LOG,
    MANAGE_SETTINGS,
    /** Edit the public website's copy, room listings and gallery. */
    MANAGE_WEBSITE
}
