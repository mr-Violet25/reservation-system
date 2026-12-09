'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const slots = require('../src/chat/slots');

test('parseGuests handles guest/pax/for patterns', () => {
  assert.equal(slots.parseGuests('2 guests'), 2);
  assert.equal(slots.parseGuests('for 4'), 4);
  assert.equal(slots.parseGuests('no number here'), null);
});

test('parseNights extracts night counts', () => {
  assert.equal(slots.parseNights('3 nights'), 3);
  assert.equal(slots.parseNights('one night'), null);
});

test('parseCheckIn handles today/tomorrow/iso/month/weekday', () => {
  const base = new Date(2026, 11, 1, 12, 0, 0);
  assert.equal(slots.parseCheckIn('today', base), '2026-12-01');
  assert.equal(slots.parseCheckIn('tomorrow', base), '2026-12-02');
  assert.equal(slots.parseCheckIn('2026-12-20', base), '2026-12-20');
  assert.equal(slots.parseCheckIn('dec 20', base), '2026-12-20');
  const friday = slots.parseCheckIn('friday', base);
  assert.match(friday, /^2026-12-\d{2}$/);
});

test('parseReference normalises SBR codes', () => {
  assert.equal(slots.parseReference('my ref is sbr-abcd1234'), 'SBR-ABCD1234');
  assert.equal(slots.parseReference('no ref here'), null);
});

test('parseContact finds email and phone', () => {
  assert.equal(slots.parseContact('email me at a@b.com'), 'a@b.com');
  assert.equal(slots.parseContact('call 09171234567'), '09171234567');
  assert.equal(slots.parseContact('nothing here'), null);
});

test('parseSlots bundles everything', () => {
  const s = slots.parseSlots('book 2 guests dec 20 for 3 nights, ref SBR-ABCD1234, email x@y.com');
  assert.equal(s.guests, 2);
  assert.equal(s.checkIn, '2026-12-20');
  assert.equal(s.reference, 'SBR-ABCD1234');
  assert.equal(s.contact, 'x@y.com');
});