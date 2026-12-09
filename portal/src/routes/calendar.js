'use strict';

const express = require('express');
const router = express.Router();
const pool = require('../db');
const { escapeIcs, compactDate, foldLine, stamp } = require('../lib/ics');

/**
 * Read-only iCal feed so rooms blocked in this system also show as busy in
 * Booking.com, Agoda or Google Calendar — the cheapest way to stop the same
 * room being sold twice on two channels.
 *
 * GET /api/calendar.ics?token=...
 *
 * The token lives in settings (`ical_token`). Anyone without it gets 404, and
 * the feed contains room names, dates and booking references only — never a
 * guest name, phone or amount.
 */
router.get('/calendar.ics', async (req, res, next) => {
  const token = String(req.query.token || '');
  try {
    const [rows] = await pool.query(
      "SELECT setting_value FROM settings WHERE setting_key = 'ical_token'"
    );
    const expected = rows.length > 0 ? String(rows[0].setting_value) : '';
    if (!expected || token !== expected) {
      return res.status(404).json({ error: 'Not found.' });
    }

    const [stays] = await pool.query(
      `SELECT r.booking_reference, r.check_in, r.check_out, rm.name AS room_name,
              r.status
         FROM reservations r
         JOIN rooms rm ON rm.id = r.room_id
        WHERE r.status IN ('PENDING','CONFIRMED','CHECKED_IN')
          AND r.check_out >= CURDATE()
        ORDER BY r.check_in`
    );
    const [blocks] = await pool.query(
      `SELECT b.id, b.start_date, b.end_date, b.reason, rm.name AS room_name
         FROM room_blocks b
         JOIN rooms rm ON rm.id = b.room_id
        WHERE b.end_date >= CURDATE()
        ORDER BY b.start_date`
    );

    const lines = [
      'BEGIN:VCALENDAR',
      'VERSION:2.0',
      'PRODID:-//Sergis Beach Resort//Reservation System//EN',
      'CALSCALE:GREGORIAN',
      'METHOD:PUBLISH',
      "X-WR-CALNAME:Sergi's Beach Resort — room occupancy",
      'X-WR-TIMEZONE:Asia/Manila'
    ];

    const now = stamp();
    for (const stay of stays) {
      lines.push(
        'BEGIN:VEVENT',
        `UID:reservation-${escapeIcs(stay.booking_reference)}@sergisresort.local`,
        `DTSTAMP:${now}`,
        `DTSTART;VALUE=DATE:${compactDate(stay.check_in)}`,
        `DTEND;VALUE=DATE:${compactDate(stay.check_out)}`,
        foldLine(`SUMMARY:${escapeIcs(stay.room_name)} — booked`),
        foldLine(`DESCRIPTION:${escapeIcs(`Booking ${stay.booking_reference} (${stay.status})`)}`),
        'TRANSP:OPAQUE',
        'END:VEVENT'
      );
    }

    for (const block of blocks) {
      lines.push(
        'BEGIN:VEVENT',
        `UID:block-${block.id}@sergisresort.local`,
        `DTSTAMP:${now}`,
        `DTSTART;VALUE=DATE:${compactDate(block.start_date)}`,
        `DTEND;VALUE=DATE:${compactDate(block.end_date)}`,
        foldLine(`SUMMARY:${escapeIcs(block.room_name)} — out of service`),
        foldLine(`DESCRIPTION:${escapeIcs(block.reason || 'Maintenance')}`),
        'TRANSP:OPAQUE',
        'END:VEVENT'
      );
    }

    lines.push('END:VCALENDAR');
    res.setHeader('Content-Type', 'text/calendar; charset=utf-8');
    res.setHeader('Content-Disposition', 'inline; filename="sergis-rooms.ics"');
    res.setHeader('Cache-Control', 'no-store');
    return res.send(lines.join('\r\n') + '\r\n');
  } catch (err) {
    return next(err);
  }
});

module.exports = router;
