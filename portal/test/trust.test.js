'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const {
  normalizeReference,
  randomCode,
  PREFIX
} = require('../src/lib/references');
const {
  priceStay,
  ruleForNight,
  parseDate,
  isoDate,
  toDateOnly
} = require('../src/lib/pricing');
const { escapeIcs, foldLine, compactDate } = require('../src/lib/ics');
const {
  confirmationEmail,
  cancellationEmail,
  expiryEmail,
  bookingSummaryLines
} = require('../src/lib/notifications');
const { securityHeaders, originAllowed } = require('../src/lib/securityHeaders');
const { isSellable, unavailableMessage } = require('../src/lib/housekeeping');

/* ── Booking references ─────────────────────────────────────────── */

test('a booking reference is short, unambiguous and prefixed', () => {
  for (let i = 0; i < 200; i += 1) {
    const code = randomCode();
    assert.equal(code.length, PREFIX.length + 8);
    assert.ok(code.startsWith(PREFIX));
    assert.match(code.slice(PREFIX.length), /^[2-9A-HJ-NP-Z]{8}$/);
  }
});

test('a typed reference is normalized, and junk is rejected', () => {
  assert.equal(normalizeReference('sbr-abcd2345'), 'SBR-ABCD2345');
  assert.equal(normalizeReference(' SBR abcd-2345 '), 'SBR-ABCD2345');
  assert.equal(normalizeReference('SBRABCD2345'), 'SBR-ABCD2345');
  assert.equal(normalizeReference('SBR-123'), null);
  assert.equal(normalizeReference(''), null);
  assert.equal(normalizeReference(null), null);
});

/* ── Housekeeping ───────────────────────────────────────────────── */

test('only clean or inspected rooms can be sold online', () => {
  assert.equal(isSellable('CLEAN'), true);
  assert.equal(isSellable('INSPECTED'), true);
  assert.equal(isSellable(null), true); // no row = never flagged
  assert.equal(isSellable('DIRTY'), false);
  assert.equal(isSellable('OUT_OF_ORDER'), false);
  assert.match(unavailableMessage('Room 101', 'OUT_OF_ORDER'), /out of order/);
  assert.match(unavailableMessage('Room 101', 'DIRTY'), /not ready/);
});

/* ── Pricing ────────────────────────────────────────────────────── */

const room = { id: 1, name: 'Room 101', rate_per_night: '2500.00', capacity: 2 };
const otherRoom = { id: 2, name: 'Villa', rate_per_night: '12000.00', capacity: 8 };
const noCharges = { taxPercent: 0, serviceChargePercent: 0 };

function date(value) {
  return parseDate(value);
}

test('a stay is priced per night, half-open on the checkout day', () => {
  const quote = priceStay(room, date('2027-01-10'), date('2027-01-13'), [], noCharges);
  assert.equal(quote.nights, 3);
  assert.equal(quote.nightlyTotal, 7500);
  assert.equal(quote.total, 7500);
  assert.deepEqual(quote.perNight.map((n) => n.date), ['2027-01-10', '2027-01-11', '2027-01-12']);
});

test('a seasonal rule applies only to the nights it covers', () => {
  const rules = [{
    id: 1, name: 'Holy Week', room_id: null,
    start_date: '2027-01-11', end_date: '2027-01-13', adjustment_percent: 20
  }];
  const quote = priceStay(room, date('2027-01-10'), date('2027-01-13'), rules, noCharges);
  // 2500 + 3000 + 3000
  assert.equal(quote.nightlyTotal, 8500);
  assert.equal(quote.perNight[0].rule, null);
  assert.equal(quote.perNight[1].rule, 'Holy Week');
});

test('a room rule beats an all-rooms rule of the same dates', () => {
  const rules = [
    { id: 2, name: 'Peak (all)', room_id: null, start_date: '2027-01-01', end_date: '2027-02-01', adjustment_percent: 15 },
    { id: 1, name: 'Villa promo', room_id: 2, start_date: '2027-01-01', end_date: '2027-02-01', adjustment_percent: -10 }
  ];
  const asVilla = priceStay(otherRoom, date('2027-01-02'), date('2027-01-03'), rules, noCharges);
  assert.equal(asVilla.nightlyTotal, 10800); // 12000 - 10%
  const asRoom = priceStay(room, date('2027-01-02'), date('2027-01-03'), rules, noCharges);
  assert.equal(asRoom.nightlyTotal, 2875); // 2500 + 15%
  assert.equal(ruleForNight(rules, date('2027-01-02'), 1).name, 'Peak (all)');
});

test('service charge and tax are applied in order and rounded to centavos', () => {
  const charges = { serviceChargePercent: 10, taxPercent: 12 };
  const quote = priceStay(room, date('2027-01-02'), date('2027-01-04'), [], charges);
  assert.equal(quote.nightlyTotal, 5000);
  assert.equal(quote.serviceCharge, 500);
  assert.equal(quote.tax, 660); // 12% of 5500
  assert.equal(quote.total, 6160);
});

test('a negative adjustment lowers the nightly total without going below zero', () => {
  const rules = [{
    id: 3, name: 'Low season', room_id: null,
    start_date: '2027-09-01', end_date: '2027-10-01', adjustment_percent: -25
  }];
  const quote = priceStay(room, date('2027-09-02'), date('2027-09-03'), rules, noCharges);
  assert.equal(quote.nightlyTotal, 1875);
  assert.ok(quote.total >= 0);
});

test('parsing and formatting dates is local, never UTC-shifted', () => {
  assert.equal(isoDate(parseDate('2027-03-05')), '2027-03-05');
  assert.equal(parseDate('2027-02-30'), null);
  assert.equal(parseDate('05/03/2027'), null);
});

test('a DATE column read back as a JS Date is formatted, not stringified', () => {
  // mysql2 returns DATE columns as Date objects; String(date).slice(0, 10)
  // produced "Mon Jun 01" and broke every date comparison downstream.
  const fromDb = new Date(2027, 5, 1);
  assert.equal(toDateOnly(fromDb), '2027-06-01');
  assert.equal(toDateOnly('2027-06-01'), '2027-06-01');
});

test('rules whose dates came back as Date objects still match their nights', () => {
  const rules = [{
    id: 1, name: 'Peak', room_id: null,
    start_date: new Date(2027, 5, 1), end_date: new Date(2027, 5, 5), adjustment_percent: 10
  }];
  const quote = priceStay(room, date('2027-06-01'), date('2027-06-03'), rules, noCharges);
  assert.equal(quote.nightlyTotal, 5500);
  assert.equal(quote.perNight[0].rule, 'Peak');
});

/* ── Calendar feed ──────────────────────────────────────────────── */

test('iCal values are escaped and dates compacted', () => {
  assert.equal(escapeIcs('Room 101; Villa, A'), 'Room 101\\; Villa\\, A');
  assert.equal(escapeIcs('line\nbreak'), 'line\\nbreak');
  assert.equal(compactDate('2027-01-09'), '20270109');
});

test('long iCal lines are folded at 75 characters', () => {
  const folded = foldLine('X'.repeat(200));
  const lines = folded.split('\r\n');
  assert.equal(lines[0].length, 75);
  assert.ok(lines.slice(1).every((line) => line.length <= 75 && line.startsWith(' ')));
  assert.equal(folded.replace(/\r\n /g, '').length, 200);
});

/* ── Notifications ──────────────────────────────────────────────── */

const booking = {
  reference: 'SBR-ABCD2345',
  guestName: 'Maria Santos',
  roomName: 'Room 101',
  checkIn: '2027-01-10',
  checkOut: '2027-01-12',
  checkInTime: '14:00',
  checkOutTime: '11:30',
  numGuests: 2,
  nightlyTotal: 5000,
  serviceCharge: 0,
  tax: 0,
  total: 5000
};

test('the confirmation carries the reserved times, not just the dates', () => {
  const mail = confirmationEmail(booking);
  assert.match(mail.body, /from 14:00/);
  assert.match(mail.body, /until 11:30/);
});

test('the receipt carries the reference, the totals and the manage link', () => {
  const mail = confirmationEmail(booking);
  assert.match(mail.subject, /SBR-ABCD2345/);
  assert.match(mail.subject, /received/i);
  assert.match(mail.body, /SBR-ABCD2345/);
  assert.match(mail.body, /Room 101/);
  assert.match(mail.body, /5,000\.00/);
  assert.match(mail.body, /not confirmed yet/);
  assert.match(mail.body, /2,500\.00/); // the 50% downpayment
  assert.match(mail.body, /booking\.html\?ref=SBR-ABCD2345/);
  assert.doesNotMatch(mail.body, /undefined/);
});

test('summary lines drop charge rows that do not apply', () => {
  const lines = bookingSummaryLines(booking);
  assert.ok(lines.some((line) => /Total payable/.test(line)));
  assert.equal(lines.some((line) => /Service charge/.test(line)), false);
});

test('cancellation and expiry messages name the booking', () => {
  assert.match(cancellationEmail(booking, 'you').body, /SBR-ABCD2345/);
  assert.match(cancellationEmail(booking, 'you').body, /has been cancelled/);
  assert.match(expiryEmail(booking).body, /released/);
  assert.match(expiryEmail(booking).body, /SBR-ABCD2345/);
});

/* ── Security headers ───────────────────────────────────────────── */

test('security headers include a content policy and frame protection', () => {
  const headers = {};
  const res = { setHeader: (key, value) => { headers[key] = value; } };
  securityHeaders()({ headers: {} }, res, () => {});
  assert.match(headers['Content-Security-Policy'], /frame-ancestors 'none'/);
  assert.equal(headers['X-Frame-Options'], 'DENY');
  assert.equal(headers['X-Content-Type-Options'], 'nosniff');
});

test('cross-origin requests are refused unless an allowlist names them', () => {
  const previous = process.env.ALLOWED_ORIGINS;
  delete process.env.ALLOWED_ORIGINS;
  try {
    assert.equal(originAllowed(undefined), true);
    assert.equal(originAllowed('https://evil.example'), false);
    process.env.ALLOWED_ORIGINS = 'https://partner.example, https://shop.example';
    assert.equal(originAllowed('https://partner.example'), true);
    assert.equal(originAllowed('https://other.example'), false);
  } finally {
    if (previous === undefined) {
      delete process.env.ALLOWED_ORIGINS;
    } else {
      process.env.ALLOWED_ORIGINS = previous;
    }
  }
});
