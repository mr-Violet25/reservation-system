const express = require('express');
const router = express.Router();
const pool = require('../db');

/**
 * POST /api/guests
 * Body: { fullName, phone?, email? }
 *
 * Finds an existing guest by email or phone, otherwise creates one.
 * Returns the guest record.
 */
router.post('/', async (req, res, next) => {
  const { fullName, phone, email } = req.body || {};

  if (!fullName || !fullName.trim()) {
    return res.status(400).json({ error: 'fullName is required.' });
  }

  try {
    let guestId;

    if (email) {
      const [existing] = await pool.query(
        'SELECT id FROM guests WHERE email = ? LIMIT 1',
        [email.trim()]
      );
      if (existing.length > 0) {
        guestId = existing[0].id;
      }
    }
    if (!guestId && phone) {
      const [existing] = await pool.query(
        'SELECT id FROM guests WHERE phone = ? LIMIT 1',
        [phone.trim()]
      );
      if (existing.length > 0) {
        guestId = existing[0].id;
      }
    }

    if (!guestId) {
      const [result] = await pool.query(
        `INSERT INTO guests (full_name, phone, email)
         VALUES (?, ?, ?)`,
        [fullName.trim(), phone || null, email || null]
      );
      guestId = result.insertId;
    }

    const [guest] = await pool.query(
      'SELECT id, full_name, phone, email FROM guests WHERE id = ?',
      [guestId]
    );

    res.json({ guest: guest[0] });
  } catch (err) {
    next(err);
  }
});

module.exports = router;
