'use strict';

/**
 * Guest-facing booking codes.
 *
 * A code is short enough to read over the phone and type from a printed
 * confirmation. The alphabet leaves out 0/O and 1/I/L so a guest cannot
 * mistype a code they only heard. ~32^8 combinations, so guessing a live
 * booking is impractical even before the email/phone check.
 */

const ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
const CODE_LENGTH = 8;
const PREFIX = 'SBR-';

function randomCode() {
  let code = '';
  for (let i = 0; i < CODE_LENGTH; i += 1) {
    code += ALPHABET[Math.floor(Math.random() * ALPHABET.length)];
  }
  return PREFIX + code;
}

/** Accepts what a guest types: lowercase, spaces, missing dashes. */
function normalizeReference(value) {
  const clean = String(value || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
  if (clean.length !== PREFIX.length - 1 + CODE_LENGTH) {
    return null;
  }
  return PREFIX + clean.slice(3);
}

/**
 * Inserts with a unique code, retrying on the (very unlikely) collision.
 * `insert` receives the code and returns the execution from mysql2.
 */
async function insertWithReference(connection, buildStatement, attempts = 5) {
  for (let attempt = 1; attempt <= attempts; attempt += 1) {
    const reference = randomCode();
    try {
      // mysql2 resolves query() to [result, fields]; the caller wants the header.
      const [result] = await buildStatement(reference);
      return { reference, result };
    } catch (err) {
      if (err.code !== 'ER_DUP_ENTRY') {
        throw err;
      }
    }
  }
  throw new Error('Could not allocate a booking reference.');
}

module.exports = { randomCode, normalizeReference, insertWithReference, PREFIX };
