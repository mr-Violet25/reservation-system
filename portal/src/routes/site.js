const express = require('express');
const router = express.Router();
const pool = require('../db');

/**
 * GET /api/site
 *
 * Public website content maintained by the desktop app: page copy in site_content and
 * visible photo tiles in site_gallery. When the CMS migration has not been applied yet the
 * endpoint answers with empty values instead of failing the whole page.
 */
router.get('/', async (_req, res, next) => {
  try {
    const [contentRows] = await pool.query(
      'SELECT content_key, content_value FROM site_content'
    );
    const [gallery] = await pool.query(
      `SELECT id, title, caption, category, image_path, sort_order
         FROM site_gallery
        WHERE active = TRUE
        ORDER BY sort_order ASC, id ASC`
    );

    const content = {};
    for (const row of contentRows) {
      content[row.content_key] = row.content_value;
    }

    res.json({ content, gallery, cms: true });
  } catch (err) {
    if (err.code === 'ER_NO_SUCH_TABLE') {
      return res.json({ content: {}, gallery: [], cms: false });
    }
    next(err);
  }
});

module.exports = router;
