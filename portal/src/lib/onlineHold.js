'use strict';

const { enqueueEmail, expiryEmail } = require('./notifications');

const SETTING_KEY = 'online_hold_hours';
const DEFAULT_SWEEP_INTERVAL_MS = 10 * 60 * 1000;
const MAX_HOLD_HOURS = 24 * 365;

let warnedMissingSettings = false;

/**
 * Resolves how long an unpaid online booking may hold its room before it is
 * cancelled. 0 disables expiry, which is the default: cancelling a guest's
 * confirmed booking without telling them is worse than a room held too long.
 *
 * ONLINE_HOLD_HOURS wins when it is set, so a deployment can change the policy
 * without editing the database. Otherwise the `online_hold_hours` setting is used.
 */
function resolveHoldHours(envValue, settingValue) {
  const fromEnv = envValue === undefined || envValue === null
    ? ''
    : String(envValue).trim();
  const raw = fromEnv === '' ? settingValue : envValue;
  if (raw === undefined || raw === null || String(raw).trim() === '') {
    return 0;
  }
  const hours = Number(String(raw).trim());
  if (!Number.isFinite(hours) || hours <= 0) {
    return 0;
  }
  return Math.min(Math.floor(hours), MAX_HOLD_HOURS);
}

async function readHoldSetting(pool) {
  try {
    const [rows] = await pool.query(
      'SELECT setting_value FROM settings WHERE setting_key = ?',
      [SETTING_KEY]
    );
    return rows.length > 0 ? rows[0].setting_value : null;
  } catch (err) {
    if (!warnedMissingSettings) {
      warnedMissingSettings = true;
      console.error('Online hold: could not read the settings table, expiry stays off.', err.message);
    }
    return null;
  }
}

/**
 * Cancels CONFIRMED, unpaid ONLINE reservations older than `hours` whose stay
 * has not started yet, and records each cancellation in audit_log in the same
 * transaction. Rows are locked first so the front desk cannot take a payment or
 * check the guest in between the select and the update.
 *
 * @returns {Promise<number>} how many reservations were cancelled
 */
async function expireUnpaidOnlineBookings(pool, hours, now = new Date()) {
  if (!Number.isFinite(hours) || hours <= 0) {
    return 0;
  }

  const cutoff = new Date(now.getTime() - hours * 60 * 60 * 1000);
  const connection = await pool.getConnection();
  try {
    await connection.beginTransaction();

    const [rows] = await connection.query(
      `SELECT r.id, r.booking_reference, DATE_FORMAT(r.check_in, '%Y-%m-%d') AS check_in,
              r.check_in_time, g.full_name AS guest_name, g.email AS guest_email,
              rm.name AS room_name
         FROM reservations r
         JOIN guests g ON g.id = r.guest_id
         JOIN rooms rm ON rm.id = r.room_id
        WHERE r.booking_source = 'ONLINE'
                    AND r.status IN ('PENDING','CONFIRMED')
          AND r.created_at < ?
          AND r.check_in > CURDATE()
          AND NOT EXISTS (SELECT 1 FROM payments p WHERE p.reservation_id = r.id)
          -- A guest who declared a GCash/Maya/bank deposit is waiting for the
          -- desk to verify it; cancelling that booking would take a paid room.
          AND NOT EXISTS (
            SELECT 1 FROM deposit_claims c
             WHERE c.reservation_id = r.id AND c.status = 'PENDING'
          )
        ORDER BY r.id
        FOR UPDATE`,
      [cutoff]
    );
    if (rows.length === 0) {
      await connection.rollback();
      return 0;
    }

    const ids = rows.map((row) => row.id);
    await connection.query(
      "UPDATE reservations SET status = 'CANCELLED' WHERE id IN (?) AND status IN ('PENDING','CONFIRMED')",
      [ids]
    );

    for (const row of rows) {
      await connection.query(
        `INSERT INTO audit_log (user_id, username, action, entity, entity_id, details)
         VALUES (NULL, 'ONLINE', 'RESERVATION_CANCELLED', 'RESERVATION', ?, ?)`,
        [row.id, `Hold expired: unpaid online booking, check-in ${row.check_in}, hold ${hours}h`]
      );

      // Tell the guest their room was released. Queued in this transaction so a
      // mail failure can never leave a vanished booking with no record of why.
      const notice = expiryEmail({
        reference: row.booking_reference,
        guestName: row.guest_name,
        roomName: row.room_name,
        checkIn: row.check_in,
        checkInTime: row.check_in_time
      });
      await enqueueEmail(connection, row.guest_email, notice.subject, notice.body,
        'RESERVATION', row.id);
    }

    await connection.commit();
    return rows.length;
  } catch (err) {
    await connection.rollback().catch(() => { /* ignore rollback errors */ });
    throw err;
  } finally {
    connection.release();
  }
}

/**
 * Runs the sweep every `intervalMs` (and once shortly after boot). The timer is
 * unref'd so it never keeps a test process or a stopped server alive.
 *
 * @returns {{sweep: Function, stop: Function}}
 */
function startOnlineHoldSweeper(pool, options = {}) {
  const intervalMs = Number(options.intervalMs) || DEFAULT_SWEEP_INTERVAL_MS;
  const now = options.now || (() => new Date());
  let running = false;

  const sweep = async () => {
    if (running) {
      return;
    }
    running = true;
    try {
      const setting = await readHoldSetting(pool);
      const hours = resolveHoldHours(process.env.ONLINE_HOLD_HOURS, setting);
      if (hours <= 0) {
        return;
      }
      const cancelled = await expireUnpaidOnlineBookings(pool, hours, now());
      if (cancelled > 0) {
        console.log(`Online hold: cancelled ${cancelled} unpaid booking(s) older than ${hours}h.`);
      }
    } catch (err) {
      console.error('Online hold sweep failed:', err.message);
    } finally {
      running = false;
    }
  };

  const timer = setInterval(sweep, intervalMs);
  if (typeof timer.unref === 'function') {
    timer.unref();
  }
  sweep();

  return {
    sweep,
    stop: () => clearInterval(timer)
  };
}

module.exports = {
  resolveHoldHours,
  expireUnpaidOnlineBookings,
  startOnlineHoldSweeper
};
