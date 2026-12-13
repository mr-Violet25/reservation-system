'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { depositReferenceUsed } = require('../src/routes/reservations');

/** A connection that answers the reference lookup and records what was asked. */
function fakeConnection(rows) {
  const queries = [];
  return {
    queries,
    async query(sql, params) {
      queries.push({ sql, params });
      return [rows];
    }
  };
}

test('a reference already claimed or already paid is reported as used', async () => {
  const connection = fakeConnection([{ 1: 1 }]);

  const used = await depositReferenceUsed(connection, 'GCASH', 'REF-123');

  assert.equal(used, true);
  assert.equal(connection.queries.length, 1);
  assert.equal(connection.queries[0].params.length, 4);
  assert.deepEqual(connection.queries[0].params, ['GCASH', 'REF-123', 'GCASH', 'REF-123']);
});

test('the lookup ignores rejected claims and never touches another method', async () => {
  const connection = fakeConnection([]);

  const used = await depositReferenceUsed(connection, 'MAYA', 'REF-999');

  assert.equal(used, false);
  const sql = connection.queries[0].sql;
  assert.match(sql, /FROM deposit_claims/);
  assert.match(sql, /status <> 'REJECTED'/);
  assert.match(sql, /FROM payments/);
});
