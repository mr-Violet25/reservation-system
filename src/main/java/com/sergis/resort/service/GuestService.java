package com.sergis.resort.service;

import com.sergis.resort.model.Guest;
import com.sergis.resort.model.Permission;
import com.sergis.resort.model.User;
import com.sergis.resort.security.Authz;

import java.util.List;
import java.util.Objects;

/** Guest records: create, edit and search by name, phone or email. */
public final class GuestService {

    public static final String GUEST_CREATED = "GUEST_CREATED";
    public static final String GUEST_UPDATED = "GUEST_UPDATED";
    private static final int SEARCH_LIMIT = 200;

    private final GuestRepository guests;
    private final AuditService audit;

    public GuestService(GuestRepository guests, AuditService audit) {
        this.guests = Objects.requireNonNull(guests, "guests");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    public List<Guest> search(User actor, String query) throws AccessDeniedException {
        Authz.require(actor, Permission.VIEW_GUESTS);
        return guests.search(query == null ? "" : query.trim(), SEARCH_LIMIT);
    }

    public Guest create(User actor, String fullName, String phone, String email, String notes)
            throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_GUESTS);
        GuestValues values = validate(fullName, phone, email, notes);

        int id = guests.insert(values.fullName(), values.phone(), values.email(), values.notes());
        audit.record(actor, GUEST_CREATED, "GUEST", id, values.fullName());
        return guests.findById(id)
                .orElseThrow(() -> new IllegalStateException("The new guest could not be read back"));
    }

    public void update(User actor, int guestId, String fullName, String phone, String email,
                       String notes) throws AccessDeniedException, BookingException {
        Authz.require(actor, Permission.MANAGE_GUESTS);
        guests.findById(guestId)
                .orElseThrow(() -> new BookingException("That guest no longer exists."));
        GuestValues values = validate(fullName, phone, email, notes);

        guests.update(guestId, values.fullName(), values.phone(), values.email(), values.notes());
        audit.record(actor, GUEST_UPDATED, "GUEST", guestId, values.fullName());
    }

    private static GuestValues validate(String fullName, String phone, String email, String notes)
            throws BookingException {
        String cleanName = text(fullName, "Guest name", 100, true);
        String cleanPhone = text(phone, "Phone", 30, false);
        String cleanEmail = text(email, "Email", 100, false);
        if (cleanEmail != null && !cleanEmail.contains("@")) {
            throw new BookingException("That email address does not look right.");
        }
        return new GuestValues(cleanName, cleanPhone, cleanEmail, text(notes, "Notes", 500, false));
    }

    private static String text(String value, String label, int maxLength, boolean required)
            throws BookingException {
        String clean = value == null ? "" : value.trim();
        if (clean.isEmpty()) {
            if (required) {
                throw new BookingException(label + " is required.");
            }
            return null;
        }
        if (clean.length() > maxLength) {
            throw new BookingException(label + " must be at most " + maxLength + " characters.");
        }
        return clean;
    }

    private record GuestValues(String fullName, String phone, String email, String notes) {
    }
}
