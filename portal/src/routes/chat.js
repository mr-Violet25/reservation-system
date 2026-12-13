'use strict';

const express = require('express');
const router = express.Router();
const pool = require('../db');
const { tokenMatches } = require('../lib/chatSecurity');

/**
 * POST /api/chat/feedback
 * Body: { conversationId, score (1-5), comment? }
 * Stores a CSAT rating for a conversation in chat_feedback.
 */
router.post('/feedback', async (req, res, next) => {
  const conversationId = Number(req.body && req.body.conversationId);
  const token = typeof (req.body && req.body.token) === 'string' ? req.body.token : '';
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
    // Only the browser holding the conversation's access token may rate it.
    const [rows] = await pool.query(
      'SELECT access_token FROM conversations WHERE id = ?',
      [conversationId]
    );
    if (rows.length === 0 || !tokenMatches(rows[0].access_token, token)) {
      return res.status(404).json({ error: 'Conversation not found.' });
    }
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