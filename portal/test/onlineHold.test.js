'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const {
  resolveHoldHours,
  expireUnpaidOnlineBookings
} = require('../src/lib/onlineHold');

/** A pool whose single connection records what the sweep does. */
function fakePool(reservationRows) {
  const state = { queries: [], committed: false, rolledBack: false, released: false };
  const connection = {
    beginTransaction: async () => {},
    query: async (sql, params) => {
      state.queries.push({ sql, params });
      if (/FROM reservations/i.test(sql)) {
        return [reservationRows, []];
      }
      return [{ affectedRows: 1 }, []];
    },
    commit: async () => { state.committed = true; },
    rollback: async () => { state.rolledBack = true; },
    release: () => { state.released = true; }
  };
  return { pool: { getConnection: async () => connection }, state };
}

test('hold hours default to off when neither source is set', () => {
  assert.equal(resolveHoldHours(undefined, null), 0);
  assert.equal(resolveHoldHours('', ''), 0);
  assert.equal(resolveHoldHours(null, undefined), 0);
});

test('the settings table value is used when the environment is empty', () => {
  assert.equal(resolveHoldHours('', '24'), 24);
  assert.equal(resolveHoldHours(undefined, ' 48 '), 48);
});

test('a configured ONLINE_HOLD_HOURS overrides the setting', () => {
  assert.equal(resolveHoldHours('72', '24'), 72);
  assert.equal(resolveHoldHours('0', '24'), 0);
});

test('invalid, negative and absurd values turn into a safe policy', () => {
  assert.equal(resolveHoldHours('soon', 'later'), 0);
  assert.equal(resolveHoldHours('-5', null), 0);
  assert.equal(resolveHoldHours('12.9', null), 12);
  assert.equal(resolveHoldHours('999999', null), 24 * 365);
});

test('a zero-hour policy never opens a connection', async () => {
  const pool = {
    getConnection: async () => {
      throw new Error('the sweep must not touch the database when disabled');
    }
  };
  assert.equal(await expireUnpaidOnlineBookings(pool, 0), 0);
  assert.equal(await expireUnpaidOnlineBookings(pool, null), 0);
});

test('expired bookings are cancelled and audited in one transaction', async () => {
  const { pool, state } = fakePool([
    { id: 7, check_in: '2027-01-10' },
    { id: 9, check_in: '2027-02-01' }
  ]);

  const cancelled = await expireUnpaidOnlineBookings(pool, 24, new Date('2027-01-01T12:00:00Z'));

  assert.equal(cancelled, 2);
  assert.equal(state.committed, true);
  assert.equal(state.rolledBack, false);
  assert.equal(state.released, true);

  const select = state.queries.find((q) => /FROM reservations/i.test(q.sql));
  assert.match(select.sql, /booking_source = 'ONLINE'/);
  assert.match(select.sql, /status IN \('PENDING','CONFIRMED'\)/);
  assert.match(select.sql, /check_in > CURDATE\(\)/);
  assert.match(select.sql, /NOT EXISTS \(SELECT 1 FROM payments/);
  assert.match(select.sql, /FROM deposit_claims c/);
  assert.match(select.sql, /c.status = 'PENDING'/);
  assert.match(select.sql, /FOR UPDATE/);
  assert.deepEqual(select.params, [new Date('2026-12-31T12:00:00Z')]);

  const update = state.queries.find((q) => /UPDATE reservations/i.test(q.sql));
  assert.match(update.sql, /SET status = 'CANCELLED'/);
  assert.deepEqual(update.params, [[7, 9]]);

  const audits = state.queries.filter((q) => /INSERT INTO audit_log/i.test(q.sql));
  assert.equal(audits.length, 2);
  assert.deepEqual(audits.map((a) => a.params[0]), [7, 9]);
  assert.ok(audits.every((a) => /Hold expired/.test(a.params[1])));
});

test('nothing is written when no booking qualifies', async () => {
  const { pool, state } = fakePool([]);

  const cancelled = await expireUnpaidOnlineBookings(pool, 24, new Date('2027-01-01T12:00:00Z'));

  assert.equal(cancelled, 0);
  assert.equal(state.committed, false);
  assert.equal(state.rolledBack, true);
  assert.equal(state.released, true);
  assert.equal(state.queries.some((q) => /UPDATE reservations|INSERT INTO audit_log/i.test(q.sql)), false);
});
