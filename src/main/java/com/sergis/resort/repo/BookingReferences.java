package com.sergis.resort.repo;

import java.security.SecureRandom;

/**
 * Guest-facing booking codes for desk bookings, matching the format the online portal
 * issues ({@code SBR-XXXXXXXX}). The alphabet omits 0/O and 1/I/L so a code can be read
 * aloud and typed without mistakes.
 */
public final class BookingReferences {

    private static final char[] ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();
    private static final int LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private BookingReferences() {
    }

    public static String next() {
        StringBuilder code = new StringBuilder("SBR-");
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return code.toString();
    }
}
