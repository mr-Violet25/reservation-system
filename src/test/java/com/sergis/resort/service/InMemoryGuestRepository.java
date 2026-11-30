package com.sergis.resort.service;

import com.sergis.resort.model.Guest;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** In-memory {@link GuestRepository}. */
final class InMemoryGuestRepository implements GuestRepository {

    private final Map<Integer, Guest> guests = new LinkedHashMap<>();
    private int nextId = 1;

    Guest seed(String fullName) {
        return seed(fullName, null, null, null);
    }

    Guest seed(String fullName, String phone, String email, String notes) {
        int id = nextId++;
        Guest guest = new Guest(id, fullName, phone, email, notes, LocalDateTime.now());
        guests.put(id, guest);
        return guest;
    }

    @Override
    public Optional<Guest> findById(int id) {
        return Optional.ofNullable(guests.get(id));
    }

    @Override
    public List<Guest> search(String query, int limit) {
        String needle = query == null ? "" : query.toLowerCase(Locale.ROOT);
        List<Guest> result = new ArrayList<>();
        for (Guest guest : guests.values()) {
            boolean matches = needle.isEmpty()
                    || contains(guest.fullName(), needle)
                    || contains(guest.phone(), needle)
                    || contains(guest.email(), needle);
            if (matches && result.size() < limit) {
                result.add(guest);
            }
        }
        return result;
    }

    @Override
    public int insert(String fullName, String phone, String email, String notes) {
        int id = nextId++;
        guests.put(id, new Guest(id, fullName, phone, email, notes, LocalDateTime.now()));
        return id;
    }

    @Override
    public void update(int id, String fullName, String phone, String email, String notes) {
        guests.put(id, new Guest(id, fullName, phone, email, notes, guests.get(id).createdAt()));
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }
}
