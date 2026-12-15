const express = require('express');
const router = express.Router();
const pool = require('../db');
const {
  parseDate, isoDate, priceStay, loadCharges, loadAllRateRules
} = require('../lib/pricing');
const { timeText, parseClock } = require('../lib/stayTimes');

/**
 * GET /api/rooms?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD&guests=N
 *            &checkInTime=HH:mm&checkOutTime=HH:mm
 *
 * Without dates: returns every active room with its rate and the website
 * listing fields maintained in the desktop app (display tag, beds, highlights, amenities,
 * photo, sort order), plus the standard arrival/departure times so the
 * availability form can start on the house defaults.
 *
 * With dates: returns active rooms that have no blocking (PENDING/CONFIRMED/
 * CHECKED_IN) stay and no maintenance block overlapping the requested half-open
 * stay [checkIn + checkInTime, checkOut + checkOutTime). The guest may pick any
 * times, so a late arrival or an early departure is compared as the exact
 * instant it starts. Without times the standard ones are assumed. Each room
 * carries the priced total for the stay, so the guest sees the same amount
 * here, in the form and in the confirmation.
 *
 * If the website tables have not been installed, the endpoint still answers from
 * the base rooms table so the site keeps working.
 */

const BASE_FIELDS = 'r.id, r.name, r.type, r.capacity, r.rate_per_night';
const SITE_FIELDS = `${BASE_FIELDS}, sc.display_tag, sc.beds, sc.highlights,
  sc.amenities, sc.image_path, sc.sort_order`;
const SITE_JOIN = ' LEFT JOIN room_site_content sc ON sc.room_id = r.id';
const SITE_ORDER = ' ORDER BY (sc.sort_order IS NULL), sc.sort_order, r.name';

/** The standard arrival/departure times the house uses by default. */
async function loadStayTimes() {
  const [rows] = await pool.query(
    "SELECT setting_key, setting_value FROM settings WHERE setting_key IN ('check_in_time','check_out_time')"
  );
  const values = Object.fromEntries(rows.map((row) => [row.setting_key, row.setting_value]));
  return {
    checkInTime: timeText(values.check_in_time, '14:00'),
    checkOutTime: timeText(values.check_out_time, '12:00')
  };
}

/** Settings when the table is reachable, house defaults when it is not. */
async function standardStayTimes() {
  try {
    return await loadStayTimes();
  } catch (err) {
    return { checkInTime: '14:00', checkOutTime: '12:00' };
  }
}

const NOT_BLOCKED = ` AND NOT EXISTS (
    SELECT 1 FROM reservations b
     WHERE b.room_id = r.id
       AND b.status IN ('PENDING','CONFIRMED','CHECKED_IN')
       AND TIMESTAMP(b.check_in, b.check_in_time) < TIMESTAMP(?, ?)
       AND TIMESTAMP(?, ?) < TIMESTAMP(b.check_out, b.check_out_time)
  ) AND NOT EXISTS (
    SELECT 1 FROM room_blocks blk
     WHERE blk.room_id = r.id
       AND blk.start_date < ?
       AND blk.end_date > ?
  )`;

/** Rooms housekeeping has not cleared cannot be sold, even when the dates are free. */
/** An out-of-order room is not advertised at all until the desk clears it. */
const NOT_OUT_OF_ORDER = ` AND NOT EXISTS (
    SELECT 1 FROM room_housekeeping hk
     WHERE hk.room_id = r.id
       AND hk.status = 'OUT_OF_ORDER'
  )`;

const NOT_SELLABLE = ` AND NOT EXISTS (
    SELECT 1 FROM room_housekeeping hk
     WHERE hk.room_id = r.id
       AND hk.status IN ('DIRTY','OUT_OF_ORDER')
  )`;

async function query(sql, params) {
  const [rows] = await pool.query(sql, params);
  return rows;
}

router.get('/', async (req, res, next) => {
  const { checkIn, checkOut } = req.query;

  // No dates -> public listing of all active rooms.
  if (!checkIn && !checkOut) {
    const defaults = await standardStayTimes();
    try {
      try {
        const rooms = await query(
          `SELECT ${SITE_FIELDS} FROM rooms r ${SITE_JOIN} WHERE r.active = TRUE${NOT_OUT_OF_ORDER}${SITE_ORDER}`
        );
        return res.json({ rooms, checkIn: null, checkOut: null, ...defaults });
      } catch (err) {
        if (err.code !== 'ER_NO_SUCH_TABLE') throw err;
        try {
          // Site content may be missing while housekeeping still exists, so keep the filter.
          const rooms = await query(
            `SELECT ${BASE_FIELDS} FROM rooms r WHERE r.active = TRUE${NOT_OUT_OF_ORDER} ORDER BY r.name`
          );
          return res.json({ rooms, checkIn: null, checkOut: null, ...defaults });
        } catch (legacyErr) {
          if (legacyErr.code !== 'ER_NO_SUCH_TABLE') throw legacyErr;
          // Older than housekeeping itself: show active rooms only.
          const rooms = await query(
            `SELECT ${BASE_FIELDS} FROM rooms r WHERE r.active = TRUE ORDER BY r.name`
          );
          return res.json({ rooms, checkIn: null, checkOut: null, ...defaults });
        }
      }
    } catch (err) {
      return next(err);
    }
  }

  // Dates provided -> availability check.
  if (!checkIn || !checkOut) {
    return res.status(400).json({ error: 'checkIn and checkOut are required together (YYYY-MM-DD).' });
  }

  const inDate = parseDate(checkIn);
  const outDate = parseDate(checkOut);
  if (!inDate || !outDate) {
    return res.status(400).json({ error: 'Invalid check-in or check-out date.' });
  }
  if (outDate <= inDate) {
    return res.status(400).json({ error: 'Check-out must be after check-in.' });
  }
  const startOfToday = new Date();
  startOfToday.setHours(0, 0, 0, 0);
  if (inDate < startOfToday) {
    return res.status(400).json({ error: 'Check-in cannot be in the past.' });
  }

  const inStr = isoDate(inDate);
  const outStr = isoDate(outDate);

  // House times unless the guest chose their own. Empty means "not supplied";
  // a value that cannot be parsed is a typo and gets a clear error instead of
  // silently searching the wrong window.
  const requestedInTime = req.query.checkInTime ? parseClock(req.query.checkInTime) : '';
  const requestedOutTime = req.query.checkOutTime ? parseClock(req.query.checkOutTime) : '';
  if ((req.query.checkInTime && !requestedInTime)
      || (req.query.checkOutTime && !requestedOutTime)) {
    return res.status(400).json({ error: 'Invalid check-in or check-out time (use HH:mm).' });
  }

  // An optional guest count narrows the result to rooms that can actually host the party.
  const guests = Number(req.query.guests);
  const partySize = Number.isInteger(guests) && guests > 0 ? guests : null;
  const capacityFilter = partySize ? ' AND r.capacity >= ?' : '';

  try {
    // One rules query and one settings read price every room in the list; doing
    // it per room would be N+1 round trips on a list the guest waits for. The
    // query has to return room-specific rules too: priceStay filters them by
    // room, so a null room id would silently price every room at the global rate.
    const [rules, charges, defaults] = await Promise.all([
      loadAllRateRules(pool, inDate, outDate),
      loadCharges(pool),
      loadStayTimes()
    ]);
    const stayTimes = {
      checkInTime: requestedInTime || defaults.checkInTime,
      checkOutTime: requestedOutTime || defaults.checkOutTime
    };
    const withPricing = (roomList) => roomList.map((room) => {
      const priced = priceStay(room, inDate, outDate, rules, charges);
      return {
        ...room,
        pricing: {
          nights: priced.nights,
          nightlyTotal: priced.nightlyTotal,
          serviceCharge: priced.serviceCharge,
          tax: priced.tax,
          total: priced.total,
          // Average per night after seasonal rules, for the "x / night" label.
          effectiveNightly: Math.round((priced.nightlyTotal / priced.nights) * 100) / 100,
          perNight: priced.perNight,
          // Seasonal rule effect vs. the room's base rate, for the portal indicator.
          seasonalAdjustment: Math.round((priced.nightlyTotal - (Number(room.rate_per_night) * priced.nights)) * 100) / 100,
          seasonalLabel: (() => {
            const baseTotal = Number(room.rate_per_night) * priced.nights;
            const adjustment = priced.nightlyTotal - baseTotal;
            if (adjustment === 0) return null;
            const ruleNames = [...new Set(priced.perNight.map((n) => n.rule).filter(Boolean))];
            if (ruleNames.length === 1) return ruleNames[0];
            if (ruleNames.length > 1) return 'Seasonal rates';
            return adjustment > 0 ? 'Peak season' : 'Promo rate';
          })()
        },
        // The booking dialog prices from `rate_per_night`; keep it consistent with
        // any seasonal rule by exposing the effective nightly rate as well.
        rate_per_night: priced.nights > 0
          ? Math.round((priced.nightlyTotal / priced.nights) * 100) / 100
          : Number(room.rate_per_night)
      };
    });

    // Compare instants: the stay starts at the chosen arrival time and ends at
    // the chosen departure time. A late checkout or early arrival stored on
    // another reservation still blocks correctly because the comparison uses
    // each reservation's own instant.
    const params = partySize
      ? [partySize, outStr, stayTimes.checkOutTime, inStr, stayTimes.checkInTime, outStr, inStr]
      : [outStr, stayTimes.checkOutTime, inStr, stayTimes.checkInTime, outStr, inStr];

    try {
      const rooms = await query(
        `SELECT ${SITE_FIELDS}
           FROM rooms r ${SITE_JOIN}
          WHERE r.active = TRUE${capacityFilter}${NOT_BLOCKED}${NOT_SELLABLE}${SITE_ORDER}`,
        params
      );
      return res.json({
        rooms: withPricing(rooms),
        checkIn: inStr,
        checkOut: outStr,
        checkInTime: stayTimes.checkInTime,
        checkOutTime: stayTimes.checkOutTime,
        guests: partySize,
        charges
      });
    } catch (err) {
      if (err.code !== 'ER_NO_SUCH_TABLE') throw err;
      try {
        // Missing site content must not cost the housekeeping filter.
        const rooms = await query(
          `SELECT ${BASE_FIELDS}
             FROM rooms r
            WHERE r.active = TRUE${capacityFilter}${NOT_BLOCKED}${NOT_SELLABLE}
            ORDER BY r.name`,
          params
        );
        return res.json({
          rooms: withPricing(rooms),
          checkIn: inStr,
          checkOut: outStr,
          checkInTime: stayTimes.checkInTime,
          checkOutTime: stayTimes.checkOutTime,
          guests: partySize,
          charges
        });
      } catch (legacyErr) {
        if (legacyErr.code !== 'ER_NO_SUCH_TABLE') throw legacyErr;
        const rooms = await query(
          `SELECT ${BASE_FIELDS}
             FROM rooms r
            WHERE r.active = TRUE${capacityFilter}${NOT_BLOCKED}
            ORDER BY r.name`,
          params
        );
        return res.json({
          rooms: withPricing(rooms),
          checkIn: inStr,
          checkOut: outStr,
          checkInTime: stayTimes.checkInTime,
          checkOutTime: stayTimes.checkOutTime,
          guests: partySize,
          charges
        });
      }
    }
  } catch (err) {
    next(err);
  }
});

module.exports = router;
