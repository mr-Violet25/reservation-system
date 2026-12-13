'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { bookingView } = require('../src/routes/reservations');

/** A stored booking as findBooking() returns it. */
function stored(overrides = {}) {
  return {
    booking_reference: 'SBR-ABCD2345',
    check_in: '2027-01-10',
    check_out: '2027-01-12',
    check_in_time: '14:00:00',
    check_out_time: '12:00:00',
    num_guests: 2,
    subtotal: '5000.00',
    discount_percent: '0.00',
    service_charge: '0.00',
    tax_amount: '0.00',
    total: '5000.00',
    paid: '0.00',
    status: 'PENDING',
    notes: null,
    created_at: new Date('2027-01-08T09:00:00'),
    booking_reference: 'SBR-ABCD2345',
    guest_name: 'Maria Santos',
    guest_email: 'maria@example.com',
    guest_phone: '+63 900 000 0000',
    room_name: 'Room 101',
    room_type: 'Standard Room',
    ...overrides
  };
}

const HOURS = 24;

test('a pending booking can be cancelled before arrival', () => {
  const view = bookingView(stored(), HOURS, new Date(2027, 0, 9, 12, 0));
  assert.equal(view.canCancel, true);
  assert.equal(view.cancelReason, null);
});

test('a pending booking cannot be cancelled once the stay has started', () => {
  const view = bookingView(stored(), HOURS, new Date(2027, 0, 10, 15, 0));
  assert.equal(view.canCancel, false);
});

test('a confirmed booking can be cancelled before the online cutoff', () => {
  const view = bookingView(
    stored({ status: 'CONFIRMED', created_at: new Date('2027-01-01T09:00:00') }),
    HOURS,
    new Date(2027, 0, 9, 13, 0)
  );
  assert.equal(view.canCancel, true);
  assert.ok(view.cancelCutoff);
});

test('a fresh booking cannot bypass the cutoff through a creation grace period', () => {
  // Created an hour ago, but the published cutoff has passed: the old 2-day
  // grace window wrongly allowed this cancellation.
  const view = bookingView(
    stored({ status: 'CONFIRMED', created_at: new Date(2027, 0, 9, 14, 0) }),
    HOURS,
    new Date(2027, 0, 9, 15, 0)
  );
  assert.equal(view.canCancel, false);
  assert.match(view.cancelReason, /cutoff/);
});

test('a closed booking is never cancellable online', () => {
  for (const status of ['CANCELLED', 'CHECKED_OUT', 'CHECKED_IN']) {
    const view = bookingView(stored({ status }), HOURS, new Date(2027, 0, 5, 12, 0));
    assert.equal(view.canCancel, false, status);
  }
});
