const express = require('express');
const router = express.Router();
const pool = require('../db');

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
  const {
    guestName, guestPhone, guestEmail,
    roomId, checkIn, checkOut, numGuests, notes
  } = req.body || {};

  if (!guestName || !roomId || !checkIn || !checkOut || !numGuests) {
    return res.status(400).json({ error: 'guestName, roomId, checkIn, checkOut and numGuests are required.' });
  }

  const inDate = new Date(checkIn);
  const outDate = new Date(checkOut);
  if (isNaN(inDate.getTime()) || isNaN(outDate.getTime())) {
    return res.status(400).json({ error: 'Invalid check-in or check-out date.' });
  }
  if (outDate <= inDate) {
    return res.status(400).json({ error: 'Check-out must be after check-in.' });
  }
  if (inDate < new Date(new Date().setHours(0, 0, 0, 0))) {
    return res.status(400).json({ error: 'Check-in cannot be in the past.' });
  }
  const guestsCount = Number(numGuests);
  if (!Number.isInteger(guestsCount) || guestsCount < 1) {
    return res.status(400).json({ error: 'numGuests must be a positive integer.' });
  }

  let connection;
  try {
    connection = await pool.getConnection();
    await connection.beginTransaction();

    // Verify the room exists and is active
    const [rooms] = await connection.query(
      'SELECT id, name, capacity, rate_per_night FROM rooms WHERE id = ? AND active = TRUE',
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
      [roomId, outDate.toISOString().slice(0, 10), inDate.toISOString().slice(0, 10)]
    );
    if (conflicts.length > 0) {
      await connection.rollback();
      return res.status(409).json({
        error: `${room.name} is already booked for some of those dates.`
      });
    }

    // Find or create the guest by email, then phone, then name
    let guestId;
    if (guestEmail) {
      const [existing] = await connection.query(
        'SELECT id FROM guests WHERE email = ? LIMIT 1',
        [guestEmail.trim()]
      );
      if (existing.length > 0) {
        guestId = existing[0].id;
      }
    }
    if (!guestId && guestPhone) {
      const [existing] = await connection.query(
        'SELECT id FROM guests WHERE phone = ? LIMIT 1',
        [guestPhone.trim()]
      );
      if (existing.length > 0) {
        guestId = existing[0].id;
      }
    }
    if (!guestId) {
      const [result] = await connection.query(
        `INSERT INTO guests (full_name, phone, email, notes)
         VALUES (?, ?, ?, ?)`,
        [guestName.trim(), guestPhone || null, guestEmail || null, notes || null]
      );
      guestId = result.insertId;
    } else {
      // Refresh contact details if we have them and they were missing before
      await connection.query(
        `UPDATE guests SET full_name = COALESCE(NULLIF(TRIM(?), ''), full_name),
                            phone = COALESCE(?, phone),
                            email = COALESCE(?, email)
         WHERE id = ?`,
        [guestName.trim(), guestPhone || null, guestEmail || null, guestId]
      );
    }

    // Price: flat nightly rate × nights, no discount for online bookings
    const nights = (outDate - inDate) / (1000 * 60 * 60 * 24);
    const rate = Number(room.rate_per_night);
    const subtotal = Math.round(rate * nights * 100) / 100;
    const total = subtotal;
    const checkInStr = inDate.toISOString().slice(0, 10);
    const checkOutStr = outDate.toISOString().slice(0, 10);

    const [result] = await connection.query(
      `INSERT INTO reservations
         (guest_id, room_id, check_in, check_out, num_guests, subtotal,
          discount_percent, total, status, notes, booking_source, created_by)
       VALUES (?, ?, ?, ?, ?, ?, 0, ?, 'CONFIRMED', ?, 'ONLINE', NULL)`,
      [guestId, roomId, checkInStr, checkOutStr, guestsCount, subtotal, total, notes || null]
    );
    const reservationId = result.insertId;

    await connection.commit();

    const [created] = await connection.query(
      `SELECT r.id, r.guest_id, r.room_id, r.check_in, r.check_out, r.num_guests,
              r.subtotal, r.discount_percent, r.total, r.status, r.notes,
              r.booking_source, r.created_at, g.full_name AS guest_name
       FROM reservations r
       JOIN guests g ON g.id = r.guest_id
       WHERE r.id = ?`,
      [reservationId]
    );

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
