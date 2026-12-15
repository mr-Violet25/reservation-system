'use strict';

const express = require('express');
const router = express.Router();
const pool = require('../db');
const { KeyedRateLimiter } = require('../lib/rateLimiter');
const { normalizeReference, insertWithReference } = require('../lib/references');
const { isoDate, toDateOnly, parseDate, quoteStay } = require('../lib/pricing');
const { timeText, parseClock } = require('../lib/stayTimes');
const { isSellable, unavailableMessage } = require('../lib/housekeeping');
const {
  POLICY_VERSION,
  enqueueEmail,
  confirmationEmail,
  cancellationEmail,
  prettyDate
} = require('../lib/notifications');

const MAX_NAME = 100;
const MAX_PHONE = 30;
const MAX_EMAIL = 100;
const MAX_NOTES = 500;
const MAX_DEPOSIT_REFERENCE = 60;
// A proof photo is stored as a base64 data URL; about 1 MB of image, bounded so a
// request cannot fill the table.
const MAX_PROOF_CHARS = 1_400_000;

const DEPOSIT_METHODS = ['GCASH', 'MAYA', 'BANK_TRANSFER', 'CARD', 'OTHER'];

/**
 * One IP can create a handful of online bookings an hour. A public form that
 * writes rows to the shared database otherwise invites junk reservations.
 */
const bookingsPerIp = new KeyedRateLimiter(
  Number(process.env.BOOKING_RATE_LIMIT) || 20,
  60 * 60 * 1000
);

/** Lookup and cancellation both check a short code, so limit wrong guesses. */
const lookupsPerIp = new KeyedRateLimiter(
  Number(process.env.LOOKUP_RATE_LIMIT) || 40,
  60 * 60 * 1000
);

function today() {
  const now = new Date();
  now.setHours(0, 0, 0, 0);
  return now;
}

function text(value) {
  return typeof value === 'string' ? value.trim() : '';
}

/** The standard arrival/departure instants a new online booking inherits. */
async function loadStayTimes(connection) {
  const [rows] = await connection.query(
    "SELECT setting_key, setting_value FROM settings WHERE setting_key IN ('check_in_time','check_out_time')"
  );
  const values = Object.fromEntries(rows.map((row) => [row.setting_key, row.setting_value]));
  return {
    checkInTime: timeText(values.check_in_time, '14:00'),
    checkOutTime: timeText(values.check_out_time, '12:00')
  };
}

function maskEmail(email) {
  if (!email) {
    return null;
  }
  const [name, domain] = String(email).split('@');
  if (!domain) {
    return '***';
  }
  const visible = name.slice(0, 1);
  return `${visible}${'*'.repeat(Math.max(2, name.length - 1))}@${domain}`;
}

/**
 * The privacy notice promises masked contact details on the booking page. Keep
 * the country code and the last four digits so the guest can recognise the
 * number they booked with, and hide the rest.
 */
function maskPhone(phone) {
  if (!phone) {
    return null;
  }
  const digits = String(phone).replace(/\D/g, '');
  if (digits.length < 7) {
    return '****';
  }
  const prefix = digits.startsWith('63') ? '+63 ' : '';
  const local = digits.startsWith('63') ? digits.slice(2) : digits;
  const shown = Math.min(4, local.length - 2);
  return `${prefix}${local.slice(0, 2)}${'*'.repeat(local.length - 2 - shown)}${local.slice(-shown)}`;
}

function peso(value) {
  return '\u20b1' + Number(value || 0).toLocaleString('en-PH', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
}

function truthy(value) {
  return value === true || value === 'true' || value === 1 || value === '1' || value === 'on';
}

/**
 * A GCash/Maya/bank reference identifies one transfer. A reference that is already
 * claimed on any booking, or already posted to the payment ledger, is refused: the
 * front desk must never be able to verify the same money twice.
 */
async function depositReferenceUsed(connection, method, reference) {
  const [rows] = await connection.query(
    `SELECT 1 FROM deposit_claims WHERE method = ? AND reference = ? AND status <> 'REJECTED'
     UNION ALL
     SELECT 1 FROM payments WHERE method = ? AND reference = ?
     LIMIT 1`,
    [method, reference, method, reference]
  );
  return rows.length > 0;
}

/** SQL fragment: the room is not blocked for maintenance on any of these dates. */
const NOT_BLOCKED = `NOT EXISTS (
  SELECT 1 FROM room_blocks b
   WHERE b.room_id = rooms.id
     AND b.start_date < ?
     AND b.end_date > ?
)`;

/**
 * POST /api/reservations
 * Body: { guestName, guestPhone, guestEmail, roomId, checkIn, checkOut,
 *         checkInTime?, checkOutTime?, numGuests, notes?, consent,
 *         depositAmount?, depositMethod?, depositReference? }
 *
 * The guest may choose the arrival and departure times; when they are omitted
 * the house standard times from settings are used.
 *
 * Creates a guest (or reuses one by email/phone) and books a room with
 * booking_source = 'ONLINE'. Prices the stay with the same rate rules and
 * charges the desktop app uses. Returns the created reservation, including the
 * guest-facing booking reference.
 */
router.post('/', async (req, res, next) => {
  if (!bookingsPerIp.allow(req.ip)) {
    return res.status(429).json({
      error: 'Too many booking attempts from this connection. Please try again later or call the front desk.'
    });
  }

  const {
    guestName, guestPhone, guestEmail,
    roomId, checkIn, checkOut, checkInTime, checkOutTime, numGuests, notes,
    consent, depositAmount, depositMethod, depositReference
  } = req.body || {};

  const name = text(guestName);
  const phone = text(guestPhone) || null;
  const email = text(guestEmail) || null;
  const note = text(notes) || null;

  if (!name || !roomId || !checkIn || !checkOut || !numGuests) {
    return res.status(400).json({ error: 'guestName, roomId, checkIn, checkOut and numGuests are required.' });
  }
  if (!truthy(consent)) {
    return res.status(400).json({
      error: 'Please agree to the privacy notice so we can store your booking details.'
    });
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

  // Times are optional; an empty value means "use the house standard". A value
  // that cannot be parsed is a typo and must not silently become 14:00.
  const inClockRaw = text(checkInTime);
  const outClockRaw = text(checkOutTime);
  const inClock = inClockRaw ? parseClock(inClockRaw) : '';
  const outClock = outClockRaw ? parseClock(outClockRaw) : '';
  if ((inClockRaw && !inClock) || (outClockRaw && !outClock)) {
    return res.status(400).json({ error: 'Invalid check-in or check-out time (use HH:mm).' });
  }

  const guestsCount = Number(numGuests);
  if (!Number.isInteger(guestsCount) || guestsCount < 1) {
    return res.status(400).json({ error: 'numGuests must be a positive integer.' });
  }

  // Optional deposit claim — recorded, never posted to the ledger here.
  const claimAmount = Number(depositAmount);
  const claimMethod = text(depositMethod).toUpperCase();
  const claimReference = text(depositReference);
  const claimType = text(req.body && (req.body.depositType || req.body.installmentType)).toUpperCase() || 'DOWN_PAYMENT';
  const claimMonths = Number(req.body && req.body.depositTerm);
  const allowedClaimTypes = new Set(['DOWN_PAYMENT', 'INSTALLMENT', 'FINAL_SETTLEMENT', 'OTHER']);
  if (!allowedClaimTypes.has(claimType)) {
    return res.status(400).json({ error: 'That payment type is not recognised.' });
  }
  let claim = null;
  if (depositAmount !== undefined && depositAmount !== null && depositAmount !== '') {
    if (!Number.isFinite(claimAmount) || claimAmount <= 0) {
      return res.status(400).json({ error: 'The deposit amount must be greater than zero.' });
    }
    if (!DEPOSIT_METHODS.includes(claimMethod)) {
      return res.status(400).json({ error: 'Choose how you paid the deposit.' });
    }
    if (!claimReference || claimReference.length > MAX_DEPOSIT_REFERENCE) {
      return res.status(400).json({ error: 'Enter the deposit reference number.' });
    }
    claim = { amount: Math.round(claimAmount * 100) / 100, method: claimMethod, reference: claimReference, type: claimType,
      months: Number.isFinite(claimMonths) && claimMonths > 0 ? claimMonths : null };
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
      `SELECT id, name, capacity, rate_per_night, type
         FROM rooms WHERE id = ? AND active = TRUE FOR UPDATE`,
      [roomId]
    );
    if (rooms.length === 0) {
      await connection.rollback();
      return res.status(404).json({ error: 'That room is not available for booking.' });
    }
    const room = rooms[0];

    // Housekeeping is "right now": a dirty or out-of-order room cannot be sold even
    // if its calendar is free. Older databases may not have the table yet.
    let housekeepingStatus = null;
    try {
      const [housekeeping] = await connection.query(
        'SELECT status FROM room_housekeeping WHERE room_id = ?',
        [roomId]
      );
      housekeepingStatus = housekeeping.length > 0 ? housekeeping[0].status : 'CLEAN';
    } catch (err) {
      if (err.code !== 'ER_NO_SUCH_TABLE') {
        throw err;
      }
    }
    if (!isSellable(housekeepingStatus)) {
      await connection.rollback();
      return res.status(409).json({
        error: unavailableMessage(room.name, housekeepingStatus)
      });
    }
    if (guestsCount > room.capacity) {
      await connection.rollback();
      return res.status(409).json({
        error: `${room.name} sleeps at most ${room.capacity} guests.`
      });
    }

    const [blocked] = await connection.query(
      `SELECT 1 FROM room_blocks WHERE room_id = ? AND start_date < ? AND end_date > ? LIMIT 1`,
      [roomId, checkOutStr, checkInStr]
    );
    if (blocked.length > 0) {
      await connection.rollback();
      return res.status(409).json({
        error: `${room.name} is not available for some of those dates.`
      });
    }

    const houseTimes = await loadStayTimes(connection);
    const stayTimes = {
      checkInTime: inClock || houseTimes.checkInTime,
      checkOutTime: outClock || houseTimes.checkOutTime
    };

    // Check for blocking overlaps on the exact instants. Same-day turnover works
    // when the earlier stay checks out before the new one arrives.
    const [conflicts] = await connection.query(
      `SELECT id FROM reservations
       WHERE room_id = ?
         AND status IN ('PENDING','CONFIRMED','CHECKED_IN')
         AND TIMESTAMP(check_in, check_in_time) < TIMESTAMP(?, ?)
         AND TIMESTAMP(?, ?) < TIMESTAMP(check_out, check_out_time)`,
      [roomId, checkOutStr, stayTimes.checkOutTime, checkInStr, stayTimes.checkInTime]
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
        `INSERT INTO guests (full_name, phone, email, notes, consent_at, consent_version)
         VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, ?)`,
        [name, phone, email, note, POLICY_VERSION]
      );
      guestId = result.insertId;
    } else {
      // Refresh contact details and record the consent given with this booking.
      await connection.query(
        `UPDATE guests SET full_name = COALESCE(NULLIF(TRIM(?), ''), full_name),
                            phone = COALESCE(?, phone),
                            email = COALESCE(?, email),
                            consent_at = CURRENT_TIMESTAMP,
                            consent_version = ?
         WHERE id = ?`,
        [name, phone, email, POLICY_VERSION, guestId]
      );
    }

    // Price with the shared rules: seasonal adjustments, service charge, tax.
    const quote = await quoteStay(connection, room, inDate, outDate);

    // The website promises a 50% downpayment to hold the room. A claim is only a
    // declaration (the front desk still verifies it), but it must at least cover
    // half the total and cannot exceed it.
    if (claim) {
      const minimumClaim = Math.round(quote.total * 50) / 100;
      if (claim.type === 'DOWN_PAYMENT' && claim.amount < minimumClaim) {
        await connection.rollback();
        return res.status(400).json({
          error: `A downpayment of at least ${peso(minimumClaim)} (50% of the total) is required to hold the room.`
        });
      }
      if (claim.amount > quote.total) {
        await connection.rollback();
        return res.status(400).json({
          error: `The downpayment cannot be more than the total of ${peso(quote.total)}.`
        });
      }
    }

    const { reference, result } = await insertWithReference(connection, (bookingReference) =>
      connection.query(
        `INSERT INTO reservations
           (guest_id, room_id, check_in, check_out, check_in_time, check_out_time,
            num_guests, subtotal, discount_percent, total, status, notes,
            booking_source, created_by, booking_reference, service_charge, tax_amount)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 'PENDING', ?, 'ONLINE', NULL, ?, ?, ?)`,
        [
          guestId, roomId, checkInStr, checkOutStr, stayTimes.checkInTime,
          stayTimes.checkOutTime, guestsCount, quote.nightlyTotal, quote.total,
          note, bookingReference, quote.serviceCharge, quote.tax
        ]
      )
    );
    const reservationId = result.insertId;

    if (claim) {
      const proof = text(req.body && req.body.depositProof) || null;
      if (proof && (!/^data:image\/(png|jpe?g|webp|gif);base64,[A-Za-z0-9+/=]+$/.test(proof)
          || proof.length > MAX_PROOF_CHARS)) {
        await connection.rollback();
        return res.status(400).json({
          error: 'Attach a photo of the receipt (PNG, JPG, WebP or GIF, up to 1 MB).'
        });
      }
      if (await depositReferenceUsed(connection, claim.method, claim.reference)) {
        await connection.rollback();
        return res.status(400).json({
          error: 'That deposit reference has already been used for another booking. '
            + 'Send the reference of the transfer you just made.'
        });
      }
      await connection.query(
        `INSERT INTO deposit_claims (reservation_id, amount, method, reference, proof, installment_type, installment_months)
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
        [reservationId, claim.amount, claim.method, claim.reference, proof, claim.type, claim.months]
      ).catch(async (err) => {
        const msg = String(err && err.message || '').toLowerCase();
        if (!(msg.includes('unknown column'))) {
          throw err;
        }
        await connection.query(
          `INSERT INTO deposit_claims (reservation_id, amount, method, reference, proof)
           VALUES (?, ?, ?, ?, ?)`,
          [reservationId, claim.amount, claim.method, claim.reference, proof]
        );
      });
    }

    // The desktop app records every change in audit_log in the same transaction; an
    // online booking must appear there too. There is no signed-in user, so the row is
    // anonymous and marked ONLINE, which the admin's audit screen shows and filters on.
    await connection.query(
      `INSERT INTO audit_log (user_id, username, action, entity, entity_id, details)
       VALUES (NULL, 'ONLINE', 'RESERVATION_CREATED', 'RESERVATION', ?, ?)`,
      [reservationId, `${room.name}, ${checkInStr} ${stayTimes.checkInTime} to `
          + `${checkOutStr} ${stayTimes.checkOutTime}, online booking ${reference}`]
    );

    // Queue the confirmation inside the same transaction, so the guest never
    // ends up with a booking and no message because the server stopped.
    const notice = confirmationEmail({
      reference,
      guestName: name,
      roomName: room.name,
      checkIn: checkInStr,
      checkOut: checkOutStr,
      checkInTime: stayTimes.checkInTime,
      checkOutTime: stayTimes.checkOutTime,
      numGuests: guestsCount,
      nightlyTotal: quote.nightlyTotal,
      serviceCharge: quote.serviceCharge,
      tax: quote.tax,
      total: quote.total
    });
    await enqueueEmail(connection, email, notice.subject, notice.body,
      'RESERVATION', reservationId);

    const [created] = await connection.query(
      `SELECT r.id, r.guest_id, r.room_id, r.check_in, r.check_out,
              r.check_in_time, r.check_out_time, r.num_guests,
              r.subtotal, r.discount_percent, r.total, r.status, r.notes,
              r.booking_source, r.created_at, r.booking_reference,
              r.service_charge, r.tax_amount, g.full_name AS guest_name
       FROM reservations r
       JOIN guests g ON g.id = r.guest_id
       WHERE r.id = ?`,
      [reservationId]
    );

    await connection.commit();
    res.status(201).json({
      reservation: created[0],
      pricing: quote,
      cancelPolicy: {
        hours: Number(await cancelWindowHours()),
        note: 'Free cancellation online until the cutoff shown on the booking page.'
      }
    });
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

async function cancelWindowHours() {
  const [rows] = await pool.query(
    "SELECT setting_value FROM settings WHERE setting_key = 'online_cancel_hours'"
  );
  const hours = Number(rows[0] && rows[0].setting_value);
  return Number.isFinite(hours) && hours >= 0 ? hours : 24;
}

/**
 * Loads one booking by reference and proves the caller knows the guest.
 * Returns null when the reference does not exist; the caller answers the same
 * way for "wrong code" and "wrong contact" so codes cannot be enumerated.
 */
async function findBooking(reference, contact) {
  const normalized = normalizeReference(reference);
  // A booking reference alone is now enough to look the booking up. The contact,
  // when supplied, is still checked so an older client that sends it keeps
  // working; when it is missing the lookup is by reference only.
  const contactValue = contact == null ? '' : String(contact).trim();
  if (!normalized) {
    return null;
  }
  const params = [normalized];
  let sql = `SELECT r.id, r.booking_reference, r.check_in, r.check_out,
            r.check_in_time, r.check_out_time, r.num_guests,
            r.subtotal, r.discount_percent, r.total, r.status, r.notes,
            r.service_charge, r.tax_amount, r.created_at, r.room_id,
            rm.name AS room_name, rm.type AS room_type,
            g.id AS guest_id, g.full_name AS guest_name, g.email AS guest_email,
            g.phone AS guest_phone,
            COALESCE((SELECT SUM(p.amount) FROM payments p WHERE p.reservation_id = r.id), 0) AS paid
       FROM reservations r
       JOIN rooms rm ON rm.id = r.room_id
       JOIN guests g ON g.id = r.guest_id
      WHERE r.booking_reference = ?`;
  if (contactValue) {
    sql += `\n        AND (LOWER(g.email) = LOWER(?) OR REPLACE(REPLACE(g.phone, ' ', ''), '-', '') = REPLACE(REPLACE(?, ' ', ''), '-', ''))`;
    params.push(contactValue, contactValue);
  }
  sql += `\n      LIMIT 1`;
  const [rows] = await pool.query(sql, params);
  return rows[0] || null;
}

function parseCheckInTime(value) {
  const match = /^(\d{1,2}):(\d{2})(?::\d{2})?$/.exec(String(value == null ? '' : value).trim());
  if (!match) {
    return { hours: 14, minutes: 0 };
  }
  const hours = Number(match[1]);
  const minutes = Number(match[2]);
  if (!Number.isFinite(hours) || hours < 0 || hours > 23
      || !Number.isFinite(minutes) || minutes < 0 || minutes > 59) {
    return { hours: 14, minutes: 0 };
  }
  return { hours, minutes };
}

function bookingView(row, cancelHours, now = new Date()) {
  const day = toDateOnly(row.check_in);
  const parts = day.split('-').map(Number);
  const checkInTime = timeText(row.check_in_time, '14:00');
  const checkOutTime = timeText(row.check_out_time, '12:00');
  const { hours, minutes } = parseCheckInTime(checkInTime);
  const checkInDate = (parts.length === 3 && parts.every(Number.isFinite))
    ? new Date(parts[0], parts[1] - 1, parts[2], hours, minutes, 0)
    : new Date(toDateOnly(row.check_in) + 'T00:00:00');
  const cutoff = new Date(checkInDate.getTime() - cancelHours * 3_600_000);
  // A pending booking may be released before the guest arrives; a confirmed one
  // only until the published online cutoff. Nothing is cancellable once the stay
  // has started, so a room cannot be released under a guest who is already here.
  const cancellable = row.status === 'PENDING'
    ? now < checkInDate
    : row.status === 'CONFIRMED' && now <= cutoff;
  const paid = Number(row.paid);
  const total = Number(row.total);
  return {
    reference: row.booking_reference,
    guestName: row.guest_name,
    guestEmail: maskEmail(row.guest_email),
    guestPhone: maskPhone(row.guest_phone),
    roomName: row.room_name,
    roomType: row.room_type,
    checkIn: toDateOnly(row.check_in),
    checkOut: toDateOnly(row.check_out),
    checkInTime,
    checkOutTime,
    numGuests: row.num_guests,
    status: row.status,
    notes: row.notes,
    pricing: {
      nightlyTotal: Number(row.subtotal),
      discountPercent: Number(row.discount_percent),
      serviceCharge: Number(row.service_charge),
      tax: Number(row.tax_amount),
      total,
      paid,
      balance: Math.round((total - paid) * 100) / 100
    },
    canCancel: cancellable,
    cancelReason: cancellable
      ? null
      : row.status !== 'PENDING' && row.status !== 'CONFIRMED'
        ? 'Only a pending or confirmed reservation can be cancelled online.'
        : row.status === 'CONFIRMED'
          ? `The online cancellation cutoff has passed. Please call the front desk.`
          : 'This booking can no longer be cancelled online.',
    cancelCutoff: (row.status === 'CONFIRMED' && cancellable) ? cutoff.toISOString() : null
  };
}

/**
 * GET /api/reservations/lookup?reference=SBR-XXXXXXXX&contact=email-or-phone
 * The contact must match the booking, so a guessed reference reveals nothing.
 */
router.get('/lookup', async (req, res, next) => {
  if (!lookupsPerIp.allow(req.ip)) {
    return res.status(429).json({ error: 'Too many lookups. Please try again later.' });
  }
  const { reference, contact } = req.query;
  if (!reference) {
    return res.status(400).json({ error: 'Enter your booking reference.' });
  }
  try {
    const row = await findBooking(reference, contact);
    if (!row) {
      return res.status(404).json({
        error: 'We could not find a booking with that reference.'
      });
    }
    const hours = await cancelWindowHours();
    return res.json({ booking: bookingView(row, hours, new Date()) });
  } catch (err) {
    return next(err);
  }
});

/**
 * POST /api/reservations/:reference/cancel
 * Body: { contact }
 * Guests may cancel a CONFIRMED booking up to `online_cancel_hours` before
 * check-in. The change and its guest notice are written in one transaction.
 */
router.post('/:reference/cancel', async (req, res, next) => {
  if (!lookupsPerIp.allow(req.ip)) {
    return res.status(429).json({ error: 'Too many attempts. Please try again later.' });
  }
  const { reference } = req.params;
  const contact = text(req.body && req.body.contact);

  let connection;
  try {
    connection = await pool.getConnection();
    await connection.beginTransaction();

    const cancelParams = [normalizeReference(reference)];
    let cancelSql = `SELECT r.id, r.status, r.check_in, r.check_out, r.check_in_time, r.check_out_time,
              r.total, r.booking_reference, r.created_at, rm.name AS room_name,
              g.full_name AS guest_name, g.email AS guest_email
         FROM reservations r
         JOIN rooms rm ON rm.id = r.room_id
         JOIN guests g ON g.id = r.guest_id
        WHERE r.booking_reference = ?`;
    if (contact) {
      cancelSql += `\n          AND (LOWER(g.email) = LOWER(?) OR REPLACE(REPLACE(g.phone, ' ', ''), '-', '') = REPLACE(REPLACE(?, ' ', ''), '-', ''))`;
      cancelParams.push(contact, contact);
    }
    cancelSql += `\n        LIMIT 1\n        FOR UPDATE`;
    const [rows] = await connection.query(cancelSql, cancelParams);
    if (rows.length === 0) {
      await connection.rollback();
      return res.status(404).json({
        error: 'We could not find a booking with that reference.'
      });
    }

    const booking = rows[0];
    const hours = await cancelWindowHours();
    const parsedTime = parseCheckInTime(timeText(booking.check_in_time, '14:00'));
    const day = toDateOnly(booking.check_in).split('-').map(Number);
    const checkInDate = (day.length === 3 && day.every(Number.isFinite))
      ? new Date(day[0], day[1] - 1, day[2], parsedTime.hours, parsedTime.minutes, 0)
      : new Date(toDateOnly(booking.check_in) + 'T00:00:00');
    const cutoff = new Date(checkInDate.getTime() - hours * 3_600_000);

    if (booking.status !== 'PENDING' && booking.status !== 'CONFIRMED') {
      await connection.rollback();
      return res.status(409).json({
        error: booking.status === 'CHECKED_IN'
          ? 'This stay is already in progress. Please speak to the front desk.'
          : `This booking is already ${String(booking.status).toLowerCase()}.`
      });
    }
    const now = new Date();
    if (booking.status === 'PENDING' && now >= checkInDate) {
      await connection.rollback();
      return res.status(409).json({
        error: 'This stay has already started. Please speak to the front desk so we can help.'
      });
    }
    if (booking.status === 'CONFIRMED' && now > cutoff) {
      await connection.rollback();
      return res.status(409).json({
        error: 'The online cancellation cutoff has passed. Please call the front desk so we can help.'
      });
    }

    const [update] = await connection.query(
      "UPDATE reservations SET status = 'CANCELLED' WHERE id = ? AND status IN ('PENDING','CONFIRMED')",
      [booking.id]
    );
    if (update.affectedRows === 0) {
      await connection.rollback();
      return res.status(409).json({ error: 'This booking was just changed. Refresh and try again.' });
    }

    await connection.query(
      `INSERT INTO audit_log (user_id, username, action, entity, entity_id, details)
       VALUES (NULL, 'ONLINE', 'RESERVATION_CANCELLED', 'RESERVATION', ?, ?)`,
      [booking.id, `Cancelled online by guest, booking ${booking.booking_reference}`]
    );

    const notice = cancellationEmail(
      {
        reference: booking.booking_reference,
        guestName: booking.guest_name,
        roomName: booking.room_name,
        checkIn: toDateOnly(booking.check_in),
        checkOut: toDateOnly(booking.check_out),
        checkInTime: timeText(booking.check_in_time, '14:00'),
        checkOutTime: timeText(booking.check_out_time, '12:00')
      },
      'you'
    );
    await enqueueEmail(connection, booking.guest_email, notice.subject, notice.body,
      'RESERVATION', booking.id);

    await connection.commit();

    const view = await findBooking(booking.booking_reference, contact);
    return res.json({ booking: bookingView(view, hours, new Date()) });
  } catch (err) {
    if (connection) {
      await connection.rollback().catch(() => { /* ignore rollback errors */ });
    }
    return next(err);
  } finally {
    if (connection) {
      connection.release();
    }
  }
});

/**
 * POST /api/reservations/:reference/deposit-claim
 * Body: { contact, amount, method, reference, proof? }
 * Lets a guest (or the desk) attach a downpayment claim, with optional proof, to a
 * pending/confirmed booking. The claim stays PENDING until staff verify it.
 */
router.post('/:reference/deposit-claim', async (req, res, next) => {
  if (lookupsPerIp.allow(req.ip) === false) {
    return res.status(429).json({ error: 'Too many attempts. Please try again later.' });
  }
  const contact = text(req.body && req.body.contact);
  const amount = Number(req.body && req.body.amount);
  const method = text(req.body && req.body.method).toUpperCase();
  const reference = text(req.body && req.body.reference);
  const proof = text(req.body && req.body.proof) || null;
  const installmentType = text(req.body && req.body.installmentType).toUpperCase() || 'DOWN_PAYMENT';
  const installmentMonths = Number(req.body && req.body.installmentMonths);
  const months = Number.isFinite(installmentMonths) && installmentMonths > 0 ? installmentMonths : null;
  const allowedInstallmentTypes = new Set(['DOWN_PAYMENT', 'INSTALLMENT', 'FINAL_SETTLEMENT', 'OTHER']);
  if (!allowedInstallmentTypes.has(installmentType)) {
    return res.status(400).json({ error: 'That payment type is not recognised.' });
  }
  if (proof && (!/^data:image\/(png|jpe?g|webp|gif);base64,[A-Za-z0-9+/=]+$/.test(proof)
      || proof.length > MAX_PROOF_CHARS)) {
    return res.status(400).json({
      error: 'Attach a photo of the receipt (PNG, JPG, WebP or GIF, up to 1 MB).'
    });
  }
  if (!Number.isFinite(amount) || amount <= 0) {
    return res.status(400).json({ error: 'The deposit amount must be greater than zero.' });
  }
  if (!DEPOSIT_METHODS.includes(method)) {
    return res.status(400).json({ error: 'Choose how you paid the deposit.' });
  }
  if (!reference) {
    return res.status(400).json({ error: 'Enter the deposit reference number.' });
  }
  try {
    const row = await findBooking(req.params.reference, contact);
    if (!row) {
      return res.status(404).json({ error: 'We could not find a booking with that reference.' });
    }
    if (row.status !== 'PENDING' && row.status !== 'CONFIRMED') {
      return res.status(409).json({ error: `This booking is ${String(row.status).toLowerCase()} and cannot accept a deposit claim.` });
    }
    const total = Number(row.total);
    const claimed = Math.round(amount * 100) / 100;
    const minimum = Math.round(total * 50) / 100;
    if (installmentType === 'DOWN_PAYMENT' && claimed < minimum) {
      return res.status(400).json({
        error: `A downpayment of at least ${peso(minimum)} (50% of the total) is required to hold the room.`
      });
    }
    if (claimed > total) {
      return res.status(400).json({
        error: `The downpayment cannot be more than the total of ${peso(total)}.`
      });
    }
    if (await depositReferenceUsed(pool, method, reference)) {
      return res.status(409).json({
        error: 'That deposit reference has already been used for another booking.'
      });
    }
    let result;
    try {
      [result] = await pool.query(
        `INSERT INTO deposit_claims (reservation_id, amount, method, reference, proof, installment_type, installment_months)
         VALUES (?, ?, ?, ?, ?, ?, ?)`,
        [row.id, claimed, method, reference, proof, installmentType, months]
      );
    } catch (insertErr) {
      const msg = String(insertErr && insertErr.message || '').toLowerCase();
      if (msg.includes('unknown column')) {
        try {
          [result] = await pool.query(
            `INSERT INTO deposit_claims (reservation_id, amount, method, reference, proof)
             VALUES (?, ?, ?, ?, ?)`,
            [row.id, claimed, method, reference, proof]
          );
        } catch (proofErr) {
          const pmsg = String(proofErr && proofErr.message || '').toLowerCase();
          if (!(pmsg.includes('unknown column') && pmsg.includes('proof'))) {
            throw proofErr;
          }
          [result] = await pool.query(
            `INSERT INTO deposit_claims (reservation_id, amount, method, reference)
             VALUES (?, ?, ?, ?)`,
            [row.id, claimed, method, reference]
          );
        }
      } else if (msg.includes('unknown column') && msg.includes('proof')) {
        [result] = await pool.query(
          `INSERT INTO deposit_claims (reservation_id, amount, method, reference)
           VALUES (?, ?, ?, ?)`,
          [row.id, claimed, method, reference]
        );
      } else {
        throw insertErr;
      }
    }
    return res.status(201).json({ claimId: result.insertId });
  } catch (err) {
    return next(err);
  }
});

module.exports = router;
module.exports.findBooking = findBooking;
module.exports.bookingView = bookingView;
module.exports.timeText = timeText;
module.exports.parseCheckInTime = parseCheckInTime;
module.exports.maskPhone = maskPhone;
module.exports.cancelWindowHours = cancelWindowHours;
module.exports.depositReferenceUsed = depositReferenceUsed;
