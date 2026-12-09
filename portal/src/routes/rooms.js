const express = require('express');
const router = express.Router();
const pool = require('../db');
const {
  parseDate, isoDate, priceStay, loadCharges, loadAllRateRules
} = require('../lib/pricing');

/**
 * GET /api/rooms?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD&guests=N
 *
 * Without dates: returns every active room with its rate and the website
 * listing fields maintained in the desktop app (display tag, beds, highlights, amenities,
 * photo, sort order).
 *
 * With dates: returns active rooms that have no blocking (CONFIRMED/CHECKED_IN)
 * stay and no maintenance block overlapping the requested half-open range
 * [checkIn, checkOut). Each room carries the priced total for the stay, so the
 * guest sees the same amount here, in the form and in the confirmation.
 *
 * If the website tables have not been installed, the endpoint still answers from
 * the base rooms table so the site keeps working.
 */

const BASE_FIELDS = 'r.id, r.name, r.type, r.capacity, r.rate_per_night';
const SITE_FIELDS = `${BASE_FIELDS}, sc.display_tag, sc.beds, sc.highlights,
  sc.amenities, sc.image_path, sc.sort_order`;
const SITE_JOIN = ' LEFT JOIN room_site_content sc ON sc.room_id = r.id';
const SITE_ORDER = ' ORDER BY (sc.sort_order IS NULL), sc.sort_order, r.name';

const NOT_BLOCKED = ` AND NOT EXISTS (
    SELECT 1 FROM reservations b
     WHERE b.room_id = r.id
       AND b.status IN ('PENDING','CONFIRMED','CHECKED_IN')
       AND b.check_in < ?
       AND b.check_out > ?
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
    try {
      try {
        const rooms = await query(
          `SELECT ${SITE_FIELDS} FROM rooms r ${SITE_JOIN} WHERE r.active = TRUE${NOT_OUT_OF_ORDER}${SITE_ORDER}`
        );
        return res.json({ rooms, checkIn: null, checkOut: null });
      } catch (err) {
        if (err.code !== 'ER_NO_SUCH_TABLE') throw err;
        try {
          // Site content may be missing while housekeeping still exists, so keep the filter.
          const rooms = await query(
            `SELECT ${BASE_FIELDS} FROM rooms r WHERE r.active = TRUE${NOT_OUT_OF_ORDER} ORDER BY r.name`
          );
          return res.json({ rooms, checkIn: null, checkOut: null });
        } catch (legacyErr) {
          if (legacyErr.code !== 'ER_NO_SUCH_TABLE') throw legacyErr;
          // Older than housekeeping itself: show active rooms only.
          const rooms = await query(
            `SELECT ${BASE_FIELDS} FROM rooms r WHERE r.active = TRUE ORDER BY r.name`
          );
          return res.json({ rooms, checkIn: null, checkOut: null });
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

  const inStr = isoDate(inDate);
  const outStr = isoDate(outDate);

  // An optional guest count narrows the result to rooms that can actually host the party.
  const guests = Number(req.query.guests);
  const partySize = Number.isInteger(guests) && guests > 0 ? guests : null;
  const capacityFilter = partySize ? ' AND r.capacity >= ?' : '';

  try {
    // One rules query and one settings read price every room in the list; doing
    // it per room would be N+1 round trips on a list the guest waits for. The
    // query has to return room-specific rules too: priceStay filters them by
    // room, so a null room id would silently price every room at the global rate.
    const [rules, charges] = await Promise.all([
      loadAllRateRules(pool, inDate, outDate),
      loadCharges(pool)
    ]);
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
          perNight: priced.perNight
        },
        // The booking dialog prices from `rate_per_night`; keep it consistent with
        // any seasonal rule by exposing the effective nightly rate as well.
        rate_per_night: priced.nights > 0
          ? Math.round((priced.nightlyTotal / priced.nights) * 100) / 100
          : Number(room.rate_per_night)
      };
    });

    const params = partySize
      ? [partySize, outStr, inStr, outStr, inStr]
      : [outStr, inStr, outStr, inStr];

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
