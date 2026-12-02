const express = require('express');
const router = express.Router();
const pool = require('../db');

/**
 * GET /api/rooms?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD
 *
 * Without checkIn/checkOut: returns every active room with its rate and the website
 * listing fields maintained in the desktop app (display tag, beds, highlights, amenities,
 * photo, sort order).
 *
 * With dates: returns active rooms that have no blocking (CONFIRMED/CHECKED_IN) stay
 * overlapping the requested half-open range [checkIn, checkOut) (for availability checks).
 *
 * If the V3 CMS tables have not been installed, the endpoint still answers from the base
 * rooms table so the site keeps working.
 */

const BASE_FIELDS = 'r.id, r.name, r.type, r.capacity, r.rate_per_night';
const SITE_FIELDS = `${BASE_FIELDS}, sc.display_tag, sc.beds, sc.highlights,
  sc.amenities, sc.image_path, sc.sort_order`;
const SITE_JOIN = ' LEFT JOIN room_site_content sc ON sc.room_id = r.id';
const SITE_ORDER = ' ORDER BY (sc.sort_order IS NULL), sc.sort_order, r.name';

const NOT_BLOCKED = ` AND NOT EXISTS (
    SELECT 1 FROM reservations b
     WHERE b.room_id = r.id
       AND b.status IN ('CONFIRMED','CHECKED_IN')
       AND b.check_in < ?
       AND b.check_out > ?
  )`;

async function query(sql, params) {
  const [rows] = await pool.query(sql, params);
  return rows;
}

/**
 * Formats a local-time Date as YYYY-MM-DD. toISOString() would convert to UTC first,
 * which moves the date back a day east of Greenwich and makes availability check the
 * wrong nights.
 */
function isoDate(date) {
  const pad = value => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

router.get('/', async (req, res, next) => {
  const { checkIn, checkOut } = req.query;

  // No dates -> public listing of all active rooms.
  if (!checkIn && !checkOut) {
    try {
      try {
        const rooms = await query(
          `SELECT ${SITE_FIELDS} FROM rooms r ${SITE_JOIN} WHERE r.active = TRUE${SITE_ORDER}`
        );
        return res.json({ rooms, checkIn: null, checkOut: null });
      } catch (err) {
        if (err.code !== 'ER_NO_SUCH_TABLE') throw err;
        const rooms = await query(
          `SELECT ${BASE_FIELDS} FROM rooms r WHERE r.active = TRUE ORDER BY r.name`
        );
        return res.json({ rooms, checkIn: null, checkOut: null });
      }
    } catch (err) {
      return next(err);
    }
  }

  // Dates provided -> availability check.
  if (!checkIn || !checkOut) {
    return res.status(400).json({ error: 'checkIn and checkOut are required together (YYYY-MM-DD).' });
  }

  const inDate = new Date(checkIn + 'T00:00:00');
  const outDate = new Date(checkOut + 'T00:00:00');
  if (isNaN(inDate.getTime()) || isNaN(outDate.getTime())) {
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
  const params = partySize ? [partySize, outStr, inStr] : [outStr, inStr];

  try {
    try {
      const rooms = await query(
        `SELECT ${SITE_FIELDS}
           FROM rooms r ${SITE_JOIN}
          WHERE r.active = TRUE${capacityFilter}${NOT_BLOCKED}${SITE_ORDER}`,
        params
      );
      return res.json({ rooms, checkIn: inStr, checkOut: outStr, guests: partySize });
    } catch (err) {
      if (err.code !== 'ER_NO_SUCH_TABLE') throw err;
      const rooms = await query(
        `SELECT ${BASE_FIELDS}
           FROM rooms r
          WHERE r.active = TRUE${capacityFilter}${NOT_BLOCKED}
          ORDER BY r.name`,
        params
      );
      return res.json({ rooms, checkIn: inStr, checkOut: outStr, guests: partySize });
    }
  } catch (err) {
    next(err);
  }
});

module.exports = router;
