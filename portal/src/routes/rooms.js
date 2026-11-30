const express = require('express');
const router = express.Router();
const pool = require('../db');

/**
 * GET /api/rooms?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD
 * Returns active rooms that have no blocking (CONFIRMED/CHECKED_IN) stay
 * overlapping the requested half-open range [checkIn, checkOut).
 */
router.get('/', async (req, res, next) => {
  const { checkIn, checkOut } = req.query;

  if (!checkIn || !checkOut) {
    return res.status(400).json({ error: 'checkIn and checkOut are required (YYYY-MM-DD).' });
  }

  const inDate = new Date(checkIn + 'T00:00:00');
  const outDate = new Date(checkOut + 'T00:00:00');
  if (isNaN(inDate.getTime()) || isNaN(outDate.getTime())) {
    return res.status(400).json({ error: 'Invalid check-in or check-out date.' });
  }
  if (outDate <= inDate) {
    return res.status(400).json({ error: 'Check-out must be after check-in.' });
  }

  const inStr = inDate.toISOString().slice(0, 10);
  const outStr = outDate.toISOString().slice(0, 10);

  try {
    const [rooms] = await pool.query(
      `SELECT r.id, r.name, r.type, r.capacity, r.rate_per_night
       FROM rooms r
       WHERE r.active = TRUE
         AND NOT EXISTS (
           SELECT 1 FROM reservations b
           WHERE b.room_id = r.id
             AND b.status IN ('CONFIRMED','CHECKED_IN')
             AND b.check_in < ?
             AND b.check_out > ?
         )
       ORDER BY r.name`,
      [outStr, inStr]
    );

    res.json({ rooms, checkIn: inStr, checkOut: outStr });
  } catch (err) {
    next(err);
  }
});

module.exports = router;
