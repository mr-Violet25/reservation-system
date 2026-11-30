package com.sergis.resort.service;

import com.sergis.resort.model.Guest;

import java.util.List;
import java.util.Optional;

/** Persistence for guests. */
public interface GuestRepository {

    Optional<Guest> findById(int id);

    /** Case-insensitive name/phone/email search; a blank query lists everyone, newest first. */
    List<Guest> search(String query, int limit);

    int insert(String fullName, String phone, String email, String notes);

    void update(int id, String fullName, String phone, String email, String notes);
}
