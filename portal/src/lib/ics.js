'use strict';

/**
 * RFC 5545 helpers for the room calendar feed. Kept free of database access so
 * they can be unit-tested without a server or a MySQL connection.
 */

function escapeIcs(value) {
  return String(value || '')
    .replace(/\\/g, '\\\\')
    .replace(/;/g, '\\;')
    .replace(/,/g, '\\,')
    .replace(/\r?\n/g, '\\n');
}

function compactDate(value) {
  // mysql2 hands back DATE columns as Date objects, not strings.
  const iso = value instanceof Date
    ? `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`
    : String(value).slice(0, 10);
  return iso.replace(/-/g, '');
}

/** Folds a long line at 75 octets, as RFC 5545 requires. */
function foldLine(line) {
  if (line.length <= 75) {
    return line;
  }
  const parts = [];
  let rest = line;
  parts.push(rest.slice(0, 75));
  rest = rest.slice(75);
  while (rest.length > 0) {
    parts.push(' ' + rest.slice(0, 74));
    rest = rest.slice(74);
  }
  return parts.join('\r\n');
}

function stamp(date = new Date()) {
  return date.toISOString().replace(/[-:]/g, '').replace(/\.\d{3}Z$/, 'Z');
}

module.exports = { escapeIcs, compactDate, foldLine, stamp };
