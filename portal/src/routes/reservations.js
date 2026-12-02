'use strict';

const express = require('express');
const router = express.Router();
const pool = require('../db');
const { KeyedRateLimiter } = require('../lib/rateLimiter');

const MAX_NAME = 100;
const MAX_PHONE = 30;
const MAX_EMAIL = 100;
const MAX_NOTES = 500;

/**
 * One IP can create a handful of online bookings an hour. A public form that
 * writes rows to the shared database otherwise invites junk reservations.
 */
const bookingsPerIp = new KeyedRateLimiter(
  Number(process.env.BOOKING_RATE_LIMIT) || 20,
  60 * 60 * 1000
);

/**
 * Parses YYYY-MM-DD as a local calendar date, rejecting impossible days.
 * `new Date('2026-12-24')` parses as UTC midnight, which shifts the date for
 * clients west of Greenwich; building the date locally keeps it as typed.
 */
function parseDate(value) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(value || ''));
  if (!match) {
    return null;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(year, month - 1, day);
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return null;
  }
  return date;
}

/** Formats a local Date as YYYY-MM-DD (never via toISOString, which uses UTC). */
function isoDate(date) {
  const pad = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** Days since the epoch at local midnight, immune to daylight-saving offsets. */
function dayNumber(date) {
  return Math.round(Date.UTC(date.getFullYear(), date.getMonth(), date.getDate()) / 86_400_000);
}

function today() {
  const now = new Date();
  now.setHours(0, 0, 0, 0);
  return now;
}

function text(value) {
  return typeof value === 'string' ? value.trim() : '';
}

/**
 * POST /api/reservations
 * Body: { guestName, guestPhone?, guestEmail?, roomId, checkIn, checkOut,
 *         numGuests, notes? }
 *
 * Creates a guest (or reuses an existing one by email/phone) and books a room
 * with booking_source = 'ONLINE'. No discount is applied to online bookings.
 * Returns the created reservation.
 */
router.post('/', async (req, res, next) => {
  if (!bookingsPerIp.allow(req.ip)) {
    return res.status(429).json({
      error: 'Too many booking attempts from this connection. Please try again later or call the front desk.'
    });
  }

  const {
    guestName, guestPhone, guestEmail,
    roomId, checkIn, checkOut, numGuests, notes
  } = req.body || {};

  const name = text(guestName);
  const phone = text(guestPhone) || null;
  const email = text(guestEmail) || null;
  const note = text(notes) || null;

  if (!name || !roomId || !checkIn || !checkOut || !numGuests) {
    return res.status(400).json({ error: 'guestName, roomId, checkIn, checkOut and numGuests are required.' });
  }
  if (name.length > MAX_NAME || (phone && phone.length > MAX_PHONE)
      || (email && email.length > MAX_EMAIL) || (note && note.length > MAX_NOTES)) {
    return res.status(400).json({ error: 'Some of those details are too long.' });
  }
  if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    return res.status(400).json({ error: 'That email address does not look right.' });
  }

  const inDate = parseDate(checkIn);
  const outDate = parseDate(checkOut);
  if (!inDate || !outDate) {
    return res.status(400).json({ error: 'Invalid check-in or check-out date.' });
  }
  if (outDate <= inDate) {
    return res.status(400).json({ error: 'Check-out must be after check-in.' });
  }
  if (inDate < today()) {
    return res.status(400).json({ error: 'Check-in cannot be in the past.' });
  }

  const guestsCount = Number(numGuests);
  if (!Number.isInteger(guestsCount) || guestsCount < 1) {
    return res.status(400).json({ error: 'numGuests must be a positive integer.' });
  }

  const checkInStr = isoDate(inDate);
  const checkOutStr = isoDate(outDate);

  let connection;
  try {
    connection = await pool.getConnection();
    await connection.beginTransaction();

    // Lock the room row first, exactly like the desktop app. Two bookings of the
    // same room — from two portal tabs, or the portal and the front desk — then
    // queue on this row, so only one can pass the overlap check below.
    const [rooms] = await connection.query(
      'SELECT id, name, capacity, rate_per_night FROM rooms WHERE id = ? AND active = TRUE FOR UPDATE',
      [roomId]
    );
    if (rooms.length === 0) {
      await connection.rollback();
      return res.status(404).json({ error: 'That room is not available for booking.' });
    }
    const room = rooms[0];
    if (guestsCount > room.capacity) {
      await connection.rollback();
      return res.status(409).json({
        error: `${room.name} sleeps at most ${room.capacity} guests.`
      });
    }

    // Check for blocking overlaps (CONFIRMED or CHECKED_IN)
    const [conflicts] = await connection.query(
      `SELECT id FROM reservations
       WHERE room_id = ?
         AND status IN ('CONFIRMED','CHECKED_IN')
         AND check_in < ?
         AND check_out > ?`,
      [roomId, checkOutStr, checkInStr]
    );
    if (conflicts.length > 0) {
      await connection.rollback();
      return res.status(409).json({
        error: `${room.name} is already booked for some of those dates.`
      });
    }

    // Find or create the guest by email, then phone
    let guestId;
    if (email) {
      const [existing] = await connection.query(
        'SELECT id FROM guests WHERE email = ? LIMIT 1',
        [email]
      );
      if (existing.length > 0) {
        guestId = existing[0].id;
      }
    }
    if (!guestId && phone) {
      const [existing] = await connection.query(
        'SELECT id FROM guests WHERE phone = ? LIMIT 1',
        [phone]
      );
      if (existing.length > 0) {
        guestId = existing[0].id;
      }
    }
    if (!guestId) {
      const [result] = await connection.query(
        `INSERT INTO guests (full_name, phone, email, notes)
         VALUES (?, ?, ?, ?)`,
        [name, phone, email, note]
      );
      guestId = result.insertId;
    } else {
      // Refresh contact details if we have them and they were missing before
      await connection.query(
        `UPDATE guests SET full_name = COALESCE(NULLIF(TRIM(?), ''), full_name),
                            phone = COALESCE(?, phone),
                            email = COALESCE(?, email)
         WHERE id = ?`,
        [name, phone, email, guestId]
      );
    }

    // Price: flat nightly rate × nights, no discount for online bookings
    const nights = dayNumber(outDate) - dayNumber(inDate);
    const rate = Number(room.rate_per_night);
    const subtotal = Math.round(rate * nights * 100) / 100;
    const total = subtotal;

    const [result] = await connection.query(
      `INSERT INTO reservations
         (guest_id, room_id, check_in, check_out, num_guests, subtotal,
          discount_percent, total, status, notes, booking_source, created_by)
       VALUES (?, ?, ?, ?, ?, ?, 0, ?, 'CONFIRMED', ?, 'ONLINE', NULL)`,
      [guestId, roomId, checkInStr, checkOutStr, guestsCount, subtotal, total, note]
    );
    const reservationId = result.insertId;

    // The desktop app records every change in audit_log in the same transaction; an
    // online booking must appear there too. There is no signed-in user, so the row is
    // anonymous and marked ONLINE, which the admin's audit screen shows and filters on.
    await connection.query(
      `INSERT INTO audit_log (user_id, username, action, entity, entity_id, details)
       VALUES (NULL, 'ONLINE', 'RESERVATION_CREATED', 'RESERVATION', ?, ?)`,
      [reservationId, `${room.name}, ${checkInStr} to ${checkOutStr}, online booking`]
    );

    const [created] = await connection.query(
      `SELECT r.id, r.guest_id, r.room_id, r.check_in, r.check_out, r.num_guests,
              r.subtotal, r.discount_percent, r.total, r.status, r.notes,
              r.booking_source, r.created_at, g.full_name AS guest_name
       FROM reservations r
       JOIN guests g ON g.id = r.guest_id
       WHERE r.id = ?`,
      [reservationId]
    );

    await connection.commit();
    res.status(201).json({ reservation: created[0] });
  } catch (err) {
    if (connection) {
      await connection.rollback().catch(() => { /* ignore rollback errors */ });
    }
    next(err);
  } finally {
    if (connection) {
      connection.release();
    }
  }
});

module.exports = router;
