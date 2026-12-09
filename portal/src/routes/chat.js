'use strict';

const express = require('express');
const router = express.Router();
const pool = require('../db');

/**
 * POST /api/chat/feedback
 * Body: { conversationId, score (1-5), comment? }
 * Stores a CSAT rating for a conversation in chat_feedback.
 */
router.post('/feedback', async (req, res, next) => {
  const conversationId = Number(req.body && req.body.conversationId);
  const score = Number(req.body && req.body.score);
  const comment = (req.body && req.body.comment)
    ? String(req.body.comment).trim().slice(0, 500)
    : null;

  if (!Number.isInteger(conversationId) || conversationId <= 0) {
    return res.status(400).json({ error: 'conversationId is required.' });
  }
  if (!Number.isFinite(score) || score < 1 || score > 5) {
    return res.status(400).json({ error: 'score must be between 1 and 5.' });
  }

  try {
    await pool.query(
      'INSERT INTO chat_feedback (conversation_id, score, comment) VALUES (?, ?, ?)',
      [conversationId, Math.round(score), comment]
    );
    return res.status(201).json({ ok: true });
  } catch (err) {
    if (err.code === 'ER_NO_SUCH_TABLE') {
      return res.status(503).json({ error: 'Feedback is not available yet.' });
    }
    return next(err);
  }
});

module.exports = router;