'use strict';

/**
 * A stored TIME may arrive as "14:00:00"; render it as HH:mm. A missing or
 * unreadable value falls back to the standard arrival/departure time.
 */
function timeText(value, fallback) {
  const match = /^(\d{1,2}):(\d{2})/.exec(String(value == null ? '' : value).trim());
  if (!match) {
    return fallback;
  }
  return `${String(Number(match[1])).padStart(2, '0')}:${match[2]}`;
}

/**
 * Parse a guest-supplied clock value ("9:30", "09:30", "09:30:00") into the
 * HH:mm stored in MySQL. Returns '' when the value is not a real time, so a
 * caller can tell a typo from a deliberately omitted time.
 */
function parseClock(value) {
  const match = /^(\d{1,2}):(\d{2})(?::\d{2})?$/.exec(String(value == null ? '' : value).trim());
  if (!match) {
    return '';
  }
  const hours = Number(match[1]);
  const minutes = Number(match[2]);
  if (hours > 23 || minutes > 59) {
    return '';
  }
  return `${String(hours).padStart(2, '0')}:${match[2]}`;
}

module.exports = { timeText, parseClock };
