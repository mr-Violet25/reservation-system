'use strict';

/**
 * Live smoke test for the running portal. Start the portal first
 * (`npm start`), then run `node scripts/smoke.js`.
 *
 * It creates a booking, a couple of chat conversations, and removes everything
 * it created at the end, so it can be run against the real database.
 */
require('dotenv').config();
const { io } = require('socket.io-client');
const pool = require('../src/db');

const BASE = process.env.SMOKE_BASE_URL || `http://127.0.0.1:${process.env.PORT || 3000}`;
const results = [];
const created = { reservations: [], guests: [], conversations: [] };
const sockets = [];

function check(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${detail ? ' — ' + detail : ''}`);
}

async function api(path, options) {
  const res = await fetch(BASE + path, options);
  let body = null;
  try {
    body = await res.json();
  } catch (err) {
    body = null;
  }
  return { status: res.status, ok: res.ok, body };
}

function connect() {
  const socket = io(BASE, { transports: ['websocket'], reconnection: false });
  sockets.push(socket);
  return socket;
}

function once(socket, event, timeoutMs = 4000) {
  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      socket.off(event, handler);
      reject(new Error(`timed out waiting for "${event}"`));
    }, timeoutMs);
    function handler(payload) {
      clearTimeout(timer);
      resolve(payload);
    }
    socket.once(event, handler);
  });
}

function uuid() {
  return require('node:crypto').randomUUID();
}

function isoDate(date) {
  const pad = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/** The standard instants a date-only search assumes, from the shared settings. */
async function stayTimes() {
  const [rows] = await pool.query(
    "SELECT setting_key, setting_value FROM settings WHERE setting_key IN ('check_in_time','check_out_time')"
  );
  const values = Object.fromEntries(rows.map((row) => [row.setting_key, row.setting_value]));
  return {
    checkInTime: String(values.check_in_time || '14:00').slice(0, 5),
    checkOutTime: String(values.check_out_time || '12:00').slice(0, 5)
  };
}

/** A two-night stay for one room that no blocking reservation overlaps. */
async function freeDates(roomId) {
  const times = await stayTimes();
  for (let offset = 120; offset < 300; offset += 2) {
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    start.setDate(start.getDate() + offset);
    const end = new Date(start);
    end.setDate(end.getDate() + 2);
    const [[conflict]] = await pool.query(
      `SELECT COUNT(*) AS n FROM reservations
        WHERE room_id = ? AND status IN ('PENDING','CONFIRMED','CHECKED_IN')
          AND TIMESTAMP(check_in, check_in_time) < TIMESTAMP(?, ?)
          AND TIMESTAMP(?, ?) < TIMESTAMP(check_out, check_out_time)`,
      [roomId, isoDate(end), times.checkOutTime, isoDate(start), times.checkInTime]
    );
    if (conflict.n === 0) {
      return { checkIn: isoDate(start), checkOut: isoDate(end) };
    }
  }
  throw new Error('no free dates found within the next 300 days');
}

function bookingBody(room, dates, name, times) {
  const body = {
    guestName: name,
    guestPhone: '+63 900 000 0000',
    roomId: room.id,
    checkIn: dates.checkIn,
    checkOut: dates.checkOut,
    numGuests: 1,
    notes: 'Smoke test booking',
    consent: true
  };
  if (times) {
    body.checkInTime = times.checkInTime;
    body.checkOutTime = times.checkOutTime;
  }
  return body;
}

async function cleanup() {
  for (const id of created.reservations) {
    await pool.query('DELETE FROM notifications WHERE related_type = ? AND related_id = ?',
      ['RESERVATION', id]).catch(() => {});
    await pool.query('DELETE FROM audit_log WHERE entity = ? AND entity_id = ?',
      ['RESERVATION', id]).catch(() => {});
    await pool.query('DELETE FROM reservations WHERE id = ?', [id]).catch(() => {});
  }
  for (const id of created.guests) {
    await pool.query('DELETE FROM guests WHERE id = ?', [id]).catch(() => {});
  }
  for (const id of created.conversations) {
    await pool.query('DELETE FROM chat_messages WHERE conversation_id = ?', [id]).catch(() => {});
    await pool.query('DELETE FROM conversations WHERE id = ?', [id]).catch(() => {});
  }
}

async function main() {
  let room;
  let a;
  let b;

  /* ── REST API ─────────────────────────────────────────────────────── */

  const health = await api('/api/health');
  check('GET /api/health answers ok with a database connection',
    health.status === 200 && health.body && health.body.ok === true && health.body.database === true,
    `${health.status}`);

  const site = await api('/api/site');
  check('GET /api/site serves the website copy and gallery',
    site.status === 200 && site.body && site.body.cms === true
      && Boolean(site.body.content && site.body.content.hero_title) && Array.isArray(site.body.gallery),
    `cms=${site.body && site.body.cms}`);

  const unknown = await api('/api/does-not-exist');
  check('an unknown API route answers JSON 404',
    unknown.status === 404 && unknown.body && unknown.body.error === 'Not found.',
    `${unknown.status}`);

  const list = await api('/api/rooms');
  check('GET /api/rooms lists the active rooms',
    list.status === 200 && Array.isArray(list.body.rooms) && list.body.rooms.length > 0
      && list.body.rooms.every((r) => r.id && r.name && r.rate_per_night !== undefined),
    `${list.status}, ${list.body && list.body.rooms ? list.body.rooms.length : 0} rooms`);

  check('GET /api/rooms exposes the standard arrival and departure times',
    /^\d{2}:\d{2}$/.test(list.body.checkInTime || '') && /^\d{2}:\d{2}$/.test(list.body.checkOutTime || ''),
    `${list.body.checkInTime} to ${list.body.checkOutTime}`);

  const badDates = await api('/api/rooms?checkIn=2026-06-10&checkOut=2026-06-09');
  check('GET /api/rooms rejects a backwards date range',
    badDates.status === 400, `${badDates.status}`);

  const badTimes = await api('/api/rooms?checkIn=2026-06-10&checkOut=2026-06-12&checkInTime=25:00');
  check('GET /api/rooms rejects an impossible arrival time',
    badTimes.status === 400, `${badTimes.status}`);

  // Book a room housekeeping has cleared: dirty and out-of-order rooms are
  // deliberately absent from the availability list, so the marketing list alone
  // is not a safe fixture for a booking test.
  const [[sellable]] = await pool.query(
    `SELECT r.id, r.name, r.capacity, r.rate_per_night
       FROM rooms r
       LEFT JOIN room_housekeeping hk ON hk.room_id = r.id
      WHERE r.active = TRUE
        AND COALESCE(hk.status, 'CLEAN') IN ('CLEAN', 'INSPECTED')
      ORDER BY r.name
      LIMIT 1`
  );
  room = sellable;
  const dates = await freeDates(room.id);

  const availability = await api(
    `/api/rooms?checkIn=${dates.checkIn}&checkOut=${dates.checkOut}&guests=1`);
  check('GET /api/rooms returns rooms available for the dates',
    availability.status === 200 && Array.isArray(availability.body.rooms)
      && availability.body.rooms.some((r) => r.id === room.id),
    `${availability.body && availability.body.rooms ? availability.body.rooms.length : 0} rooms free`);

  const customTimes = await api(
    `/api/rooms?checkIn=${dates.checkIn}&checkOut=${dates.checkOut}`
    + '&checkInTime=15:30&checkOutTime=11:15&guests=1');
  check('GET /api/rooms searches the times the guest chose',
    customTimes.status === 200 && customTimes.body.checkInTime === '15:30'
      && customTimes.body.checkOutTime === '11:15'
      && customTimes.body.rooms.some((r) => r.id === room.id),
    `${customTimes.body && customTimes.body.checkInTime} to ${customTimes.body && customTimes.body.checkOutTime}`);

  // A room housekeeping has not cleared must stay off the booking page and be refused.
  const [[outOfOrder]] = await pool.query(
    `SELECT h.room_id AS id, r.name FROM room_housekeeping h
       JOIN rooms r ON r.id = h.room_id
      WHERE h.status = 'OUT_OF_ORDER' AND r.active = TRUE
      LIMIT 1`
  );
  if (outOfOrder) {
    const oooAvailability = await api(
      `/api/rooms?checkIn=${dates.checkIn}&checkOut=${dates.checkOut}&guests=1`);
    check('an out-of-order room is not offered online',
      oooAvailability.status === 200
        && oooAvailability.body.rooms.every((r) => r.id !== outOfOrder.id),
      outOfOrder.name);

    const oooBooking = await api('/api/reservations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(bookingBody({ id: outOfOrder.id }, dates, 'Out Of Order Guest'))
    });
    check('an out-of-order room cannot be booked online',
      oooBooking.status === 409,
      `${oooBooking.status} ${oooBooking.body && oooBooking.body.error}`);
  } else {
    check('an out-of-order room is kept off the booking page', true,
      'skipped: no out-of-order room configured');
  }

  const past = await api('/api/reservations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(bookingBody(room, { checkIn: '2020-01-10', checkOut: '2020-01-12' }, 'Past Guest'))
  });
  check('a booking in the past is rejected', past.status === 400, `${past.status}`);

  const badEmail = await api('/api/reservations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...bookingBody(room, dates, 'Bad Email'), guestEmail: 'not-an-email' })
  });
  check('a malformed email is rejected', badEmail.status === 400, `${badEmail.status}`);

  const tooMany = await api('/api/reservations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...bookingBody(room, dates, 'Big Group'), numGuests: room.capacity + 1 })
  });
  check('a party larger than the room is rejected', tooMany.status === 409, `${tooMany.status}`);

  const noConsent = await api('/api/reservations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...bookingBody(room, dates, 'No Consent'), consent: false })
  });
  check('a booking without privacy consent is rejected', noConsent.status === 400,
    `${noConsent.status}`);

  const chosenTimes = { checkInTime: '15:30', checkOutTime: '11:15' };
  const created1 = await api('/api/reservations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(bookingBody(room, dates, `Smoke Guest ${Date.now()}`, chosenTimes))
  });
  const reservation1 = created1.body && created1.body.reservation;
  if (reservation1) {
    created.reservations.push(reservation1.id);
    created.guests.push(reservation1.guest_id);
  }
  const nights = 2;
  check('POST /api/reservations creates an online booking',
    created1.status === 201 && reservation1 && reservation1.booking_source === 'ONLINE'
      && /^SBR-[2-9A-Z]{8}$/.test(reservation1.booking_reference || '')
      && reservation1.status === 'PENDING' && Number(reservation1.discount_percent) === 0
      && String(reservation1.check_in_time).startsWith(chosenTimes.checkInTime)
      && String(reservation1.check_out_time).startsWith(chosenTimes.checkOutTime)
      && Number(reservation1.total) === Math.round(Number(room.rate_per_night) * nights * 100) / 100,
    `#${reservation1 && reservation1.id}, ref ${reservation1 && reservation1.booking_reference}, total ${reservation1 && reservation1.total}`);

  if (reservation1 && reservation1.booking_reference) {
    const lookup = await api(`/api/reservations/lookup?reference=${reservation1.booking_reference}`
      + `&contact=${encodeURIComponent(bookingBody(room, dates, 'x').guestPhone)}`);
    check('a guest can open the booking with its reference and phone',
      lookup.status === 200 && lookup.body.booking.reference === reservation1.booking_reference,
      `${lookup.status}`);
    const noContact = await api(`/api/reservations/lookup?reference=${reservation1.booking_reference}`);
    check('the reference alone is not enough to open a booking',
      noContact.status === 400, `${noContact.status}`);
    const wrongContact = await api(`/api/reservations/lookup?reference=${reservation1.booking_reference}`
      + '&contact=nobody%40example.com');
    check('a wrong contact still does not match the booking',
      wrongContact.status === 404, `${wrongContact.status}`);

    const phone = bookingBody(room, dates, 'x').guestPhone;
    const cancelNoContact = await api(
      `/api/reservations/${reservation1.booking_reference}/cancel`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({})
      }
    );
    check('a guest cannot cancel with the reference alone',
      cancelNoContact.status === 400, `${cancelNoContact.status}`);

    const claimBase = `/api/reservations/${reservation1.booking_reference}/deposit-claim`;
    const claimNoContact = await api(claimBase, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ amount: Number(reservation1.total) / 2, method: 'GCASH', reference: 'SMOKE-NC' })
    });
    check('a deposit claim needs the guest contact',
      claimNoContact.status === 400, `${claimNoContact.status}`);

    const lowClaim = await api(claimBase, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ contact: phone, amount: 1, method: 'GCASH', reference: 'SMOKE-LOW' })
    });
    check('a deposit claim below 50% is rejected',
      lowClaim.status === 400, `${lowClaim.status}`);

    const goodClaim = await api(claimBase, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        contact: phone,
        amount: Number(reservation1.total) / 2,
        method: 'GCASH',
        reference: 'SMOKE-OK'
      })
    });
    check('a 50% deposit claim is accepted',
      goodClaim.status === 201, `${goodClaim.status} ${goodClaim.body && goodClaim.body.error}`);
  }

  const stored = reservation1
    ? (await pool.query(
      `SELECT booking_source, created_by, total, status FROM reservations WHERE id = ?`,
      [reservation1.id]))[0][0]
    : null;
  check('the online booking is stored in MySQL with the same price',
    stored && stored.booking_source === 'ONLINE' && stored.created_by === null
      && Number(stored.total) === Number(reservation1.total) && stored.status === 'PENDING',
    stored ? `${stored.booking_source}, created_by=${stored.created_by}` : 'not stored');

  const duplicate = await api('/api/reservations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(bookingBody(room, dates, `Smoke Guest ${Date.now()}`))
  });
  check('a second booking of the same room and dates gets "already booked"',
    duplicate.status === 409, `${duplicate.status} ${duplicate.body && duplicate.body.error}`);

  /* A raced pair: the room row lock must let exactly one through. */
  const raceDates = await freeDates(room.id);
  const raceResponses = await Promise.all([
    api('/api/reservations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(bookingBody(room, raceDates, `Race One ${Date.now()}`))
    }),
    api('/api/reservations', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(bookingBody(room, raceDates, `Race Two ${Date.now()}`))
    })
  ]);
  for (const response of raceResponses) {
    if (response.status === 201) {
      created.reservations.push(response.body.reservation.id);
      created.guests.push(response.body.reservation.guest_id);
    }
  }
  const winners = raceResponses.filter((r) => r.status === 201).length;
  const losers = raceResponses.filter((r) => r.status === 409).length;
  check('two simultaneous bookings of the same room: exactly one succeeds',
    winners === 1 && losers === 1,
    raceResponses.map((r) => r.status).join(' / '));

  const [[doubleBooked]] = await pool.query(
    `SELECT COUNT(*) AS n FROM reservations
      WHERE room_id = ? AND status IN ('PENDING','CONFIRMED','CHECKED_IN')
        AND TIMESTAMP(check_in, check_in_time) < TIMESTAMP(?, ?)
        AND TIMESTAMP(?, ?) < TIMESTAMP(check_out, check_out_time)`,
    [room.id, raceDates.checkOut, (await stayTimes()).checkOutTime,
      raceDates.checkIn, (await stayTimes()).checkInTime]
  );
  check('the database holds only one winner for those dates',
    doubleBooked.n === 1, `${doubleBooked.n} blocking reservations`);

  /* ── Socket.IO chat ──────────────────────────────────────────────── */

  a = connect();
  await once(a, 'connect');
  a.emit('join', { conversationId: null, token: null, guestName: 'Smoke Guest' });
  const joinedA = await once(a, 'joined');
  created.conversations.push(joinedA.conversationId);
  check('a guest joins and gets a conversation with an access token',
    Number.isInteger(joinedA.conversationId) && /^[0-9a-f]{48}$/.test(joinedA.token || '')
      && Array.isArray(joinedA.messages),
    `conversation #${joinedA.conversationId}`);

  const askId = uuid();
  a.emit('message', {
    conversationId: joinedA.conversationId,
    senderType: 'staff',
    senderName: 'Manager',
    message: 'What time is check-in?',
    clientId: askId
  });
  const replyA = await once(a, 'message');
  check('a browser cannot post as staff and the assistant answers',
    replyA.senderType === 'guest' && replyA.senderName !== 'Manager'
      && /14:00/.test(replyA.aiReply || ''),
    `sender=${replyA.senderType}/${replyA.senderName}`);

  const [guestRow] = await pool.query(
    'SELECT sender_type, sender_name FROM chat_messages WHERE conversation_id = ? AND client_message_id = ?',
    [joinedA.conversationId, askId]);
  check('the impersonated message is stored as a guest message',
    guestRow.length === 1 && guestRow[0].sender_type === 'guest' && guestRow[0].sender_name !== 'Manager',
    guestRow.length ? `${guestRow[0].sender_type}/${guestRow[0].sender_name}` : 'missing');

  // Same message resent (a reconnect resend): no duplicate row, no broadcast.
  let duplicateBroadcast = false;
  const watch = () => { duplicateBroadcast = true; };
  a.on('message', watch);
  a.emit('message', {
    conversationId: joinedA.conversationId,
    message: 'What time is check-in?',
    clientId: askId
  });
  await new Promise((resolve) => setTimeout(resolve, 700));
  a.off('message', watch);
  const [dupeRows] = await pool.query(
    'SELECT COUNT(*) AS n FROM chat_messages WHERE conversation_id = ? AND client_message_id = ?',
    [joinedA.conversationId, askId]
  );
  check('a resent message is stored once and not broadcast twice',
    dupeRows[0].n === 1 && duplicateBroadcast === false,
    `${dupeRows[0].n} rows, broadcast=${duplicateBroadcast}`);

  const longId = uuid();
  a.emit('message', {
    conversationId: joinedA.conversationId,
    message: 'x'.repeat(2500),
    clientId: longId
  });
  await once(a, 'message');
  const [longRow] = await pool.query(
    'SELECT CHAR_LENGTH(message) AS n FROM chat_messages WHERE conversation_id = ? AND client_message_id = ?',
    [joinedA.conversationId, longId]);
  check('an oversized message is capped at 1000 characters',
    longRow.length === 1 && longRow[0].n === 1000, `${longRow[0] && longRow[0].n} chars`);

  await new Promise((resolve) => setTimeout(resolve, 1200));
  const watermarkBefore = (await pool.query(
    'SELECT MAX(updated_at) AS latest FROM conversations'))[0][0].latest;

  // The oversized message above already counts as miss 1, so two more unknowns
  // reach the third miss that hands off to a human.
  let escalated = null;
  for (let i = 0; i < 2; i++) {
    const escalateId = uuid();
    a.emit('message', {
      conversationId: joinedA.conversationId,
      message: 'Do you host weddings next June?',
      clientId: escalateId
    });
    escalated = await once(a, 'message');
  }
  const [convRow] = await pool.query(
    'SELECT status, needs_human, updated_at FROM conversations WHERE id = ?',
    [joinedA.conversationId]);
  const watermarkAfter = (await pool.query(
    'SELECT MAX(updated_at) AS latest FROM conversations'))[0][0].latest;
  check('an unanswerable question flags the conversation for a human',
    escalated.needsHuman === true && convRow[0].status === 'WAITING_STAFF'
      && convRow[0].needs_human === 1,
    `${convRow[0].status}, needs_human=${convRow[0].needs_human}`);
  check('new chat activity moves the watermark the desktop app polls',
    new Date(watermarkAfter) > new Date(watermarkBefore),
    `${new Date(watermarkBefore).toISOString()} -> ${new Date(watermarkAfter).toISOString()}`);

  // A guessed conversation id without the token must not read its messages.
  b = connect();
  await once(b, 'connect');
  b.emit('join', {
    conversationId: joinedA.conversationId,
    token: 'f'.repeat(48),
    guestName: 'Intruder'
  });
  const joinedB = await once(b, 'joined');
  created.conversations.push(joinedB.conversationId);
  check('a wrong token cannot join someone else\'s conversation',
    joinedB.conversationId !== joinedA.conversationId && joinedB.messages.length === 0,
    `got conversation #${joinedB.conversationId}`);

  const [leak] = await pool.query(
    'SELECT COUNT(*) AS n FROM chat_messages WHERE conversation_id = ?',
    [joinedB.conversationId]);
  check('the rejected join cannot post into the original conversation',
    leak[0].n === 0, `${leak[0].n} messages in the new conversation`);

  // The saved token restores the same conversation and its history.
  const c = connect();
  await once(c, 'connect');
  c.emit('join', {
    conversationId: joinedA.conversationId,
    token: joinedA.token,
    guestName: 'Smoke Guest'
  });
  const rejoin = await once(c, 'joined');
  check('the saved token restores the conversation history',
    rejoin.conversationId === joinedA.conversationId
      && rejoin.messages.length >= 4
      && rejoin.messages.some((m) => m.sender_type === 'ai'),
    `#${rejoin.conversationId}, ${rejoin.messages.length} messages`);

  // Flooding one socket must be stopped.
  let errors = 0;
  b.on('error', () => { errors++; });
  for (let i = 0; i < 15; i++) {
    b.emit('message', { message: `flood ${i}`, clientId: uuid() });
  }
  await new Promise((resolve) => setTimeout(resolve, 2000));
  check('a flood of messages is rate limited', errors > 0, `${errors} errors`);

    // Count guest messages only: each accepted one also stores an AI reply, so the
  // total row count is about twice the per-socket limit.
  const [storedB] = await pool.query(
    "SELECT COUNT(*) AS n FROM chat_messages WHERE conversation_id = ? AND sender_type = 'guest'",
    [joinedB.conversationId]
  );
  check('the rate-limited socket stops storing messages past the limit',
    storedB[0].n <= 12, `${storedB[0].n} guest messages stored after 15 attempts`);
}

main()
  .catch((err) => {
    check('smoke test run', false, err.message);
  })
  .finally(async () => {
    for (const socket of sockets) {
      socket.close();
    }
    await cleanup();
    await pool.end();
    const failed = results.filter((r) => !r.ok);
    console.log(`\n${results.length - failed.length}/${results.length} checks passed`);
    process.exit(failed.length === 0 ? 0 : 1);
  });
