'use strict';

const crypto = require('crypto');

/** Longest guest message the portal stores and broadcasts. */
const MAX_MESSAGE = 1000;
const MAX_NAME = 100;

/** 24 random bytes = 48 hex characters, unguessable and safe in a URL/JSON field. */
function newToken() {
  return crypto.randomBytes(24).toString('hex');
}

/**
 * Compares a stored conversation token with the one the browser sent.
 * Constant time, and a missing or malformed token never matches.
 */
function tokenMatches(stored, provided) {
  // An empty token (a conversation from before V4, or a client that sent nothing)
  // must never match, so two empty strings are rejected rather than accepted.
  if (typeof stored !== 'string' || typeof provided !== 'string'
      || stored.length === 0 || provided.length === 0) {
    return false;
  }
  const a = Buffer.from(stored, 'utf8');
  const b = Buffer.from(provided, 'utf8');
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

/** Keeps a display name printable and bounded; never trust the browser's value. */
function cleanName(value) {
  if (typeof value !== 'string') {
    return 'Guest';
  }
  const name = value
    .replace(/[\u0000-\u001F\u007F]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, MAX_NAME);
  return name || 'Guest';
}

/** Strips control characters, trims and caps the length; '' means "not a message". */
function cleanMessage(value) {
  if (typeof value !== 'string') {
    return '';
  }
  return value
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, '')
    .trim()
    .slice(0, MAX_MESSAGE);
}

/**
 * Client message ids are the browser's own UUIDs. Only accept a conservative
 * character set so an attacker cannot use the column as a dumping ground.
 */
function cleanClientId(value) {
  if (typeof value !== 'string') {
    return null;
  }
  const id = value.trim();
  return /^[A-Za-z0-9_-]{8,64}$/.test(id) ? id : null;
}

module.exports = {
  MAX_MESSAGE,
  newToken,
  tokenMatches,
  cleanName,
  cleanMessage,
  cleanClientId
};
