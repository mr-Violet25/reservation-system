'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const {
  newToken,
  tokenMatches,
  cleanName,
  cleanMessage,
  cleanClientId
} = require('../src/lib/chatSecurity');
const { RateLimiter, KeyedRateLimiter } = require('../src/lib/rateLimiter');
const { aiReply } = require('../src/lib/ai');

test('a new chat token is 48 hex characters and unique', () => {
  const first = newToken();
  const second = newToken();
  assert.match(first, /^[0-9a-f]{48}$/);
  assert.notEqual(first, second);
});

test('only the exact conversation token matches', () => {
  const token = newToken();
  assert.equal(tokenMatches(token, token), true);
  assert.equal(tokenMatches(token, newToken()), false);
  assert.equal(tokenMatches(token, token.slice(0, 47)), false);
  assert.equal(tokenMatches(token.toUpperCase(), token), false);
});

test('a missing or non-string token never matches', () => {
  assert.equal(tokenMatches(null, 'abc'), false);
  assert.equal(tokenMatches('abc', null), false);
  assert.equal(tokenMatches(undefined, undefined), false);
  assert.equal(tokenMatches('abc', 123), false);
  assert.equal(tokenMatches('', ''), false);
});

test('guest names are cleaned, bounded and defaulted', () => {
  assert.equal(cleanName('  Juan   Dela Cruz  '), 'Juan Dela Cruz');
  assert.equal(cleanName(''), 'Guest');
  assert.equal(cleanName(null), 'Guest');
  assert.equal(cleanName('bad\u0000name'), 'bad name');
  assert.equal(cleanName('x'.repeat(300)).length, 100);
});

test('messages are trimmed, stripped of control characters and capped', () => {
  assert.equal(cleanMessage('  hello  '), 'hello');
  assert.equal(cleanMessage('   '), '');
  assert.equal(cleanMessage(null), '');
  assert.equal(cleanMessage('a\u0000b\u001Fc'), 'abc');
  assert.equal(cleanMessage('line one\nline two'), 'line one\nline two');
  assert.equal(cleanMessage('x'.repeat(4000)).length, 1000);
});

test('client message ids accept browser UUIDs only', () => {
  assert.equal(cleanClientId('1b4e28ba-2fa1-11d2-883f-0016d3cca427'),
    '1b4e28ba-2fa1-11d2-883f-0016d3cca427');
  assert.equal(cleanClientId('m1a2b3c4d5'), 'm1a2b3c4d5');
  assert.equal(cleanClientId('short'), null);
  assert.equal(cleanClientId('has spaces in it'), null);
  assert.equal(cleanClientId("drop table users"), null);
  assert.equal(cleanClientId(null), null);
  assert.equal(cleanClientId('x'.repeat(65)), null);
});

test('a rate limiter allows the limit then blocks until the window passes', () => {
  const limiter = new RateLimiter(3, 1000);
  assert.equal(limiter.allow(0), true);
  assert.equal(limiter.allow(10), true);
  assert.equal(limiter.allow(20), true);
  assert.equal(limiter.allow(30), false);
  // One second after the first hit, one slot frees up
  assert.equal(limiter.allow(1000), true);
  assert.equal(limiter.allow(1001), false);
});

test('keyed limiters track each key separately and stay bounded', () => {
  const limiter = new KeyedRateLimiter(2, 1000, 3);
  assert.equal(limiter.allow('a', 0), true);
  assert.equal(limiter.allow('a', 0), true);
  assert.equal(limiter.allow('a', 0), false);
  assert.equal(limiter.allow('b', 0), true);

  // A fourth distinct key evicts idle keys instead of growing forever
  limiter.allow('c', 0);
  limiter.allow('d', 0);
  assert.ok(limiter.entries.size <= 3);
});

test('the assistant answers common questions', () => {
  const welcome = aiReply('Hello');
  assert.equal(welcome.handled, true);
  assert.match(welcome.reply, /Welcome to Sergi's Beach Resort/);

  assert.match(aiReply('what time is check in').reply, /14:00/);
  assert.match(aiReply('what time is check-out').reply, /12:00/);
  assert.match(aiReply('how much per night').reply, /quoted live/i);
  assert.match(aiReply('do you have wifi and parking').reply, /Wi-Fi/);
  assert.match(aiReply('can I pay with gcash').reply, /GCash/);
  assert.match(aiReply('thanks!').reply, /welcome/i);
});

test('a booking question opens the guided booking flow', () => {
  const booking = aiReply('I want to book a room');
  assert.equal(booking.handled, true);
  assert.equal(booking.action, 'book');
});

test('an unknown question is left for a human', () => {
  const unknown = aiReply('Do you host weddings next June?');
  assert.deepEqual(unknown, { reply: null, handled: false });
  assert.equal(aiReply('').handled, false);
});
