'use strict';

// Stub the reservations route module before dialogue is loaded so the real
// MySQL pool (which would keep the test process alive) is never imported.
const reservationsStub = {
  findBooking: async () => null,
  bookingView: (row) => row,
  cancelWindowHours: async () => 24
};
require.cache[require.resolve('../src/routes/reservations')] = {
  id: require.resolve('../src/routes/reservations'),
  filename: require.resolve('../src/routes/reservations'),
  loaded: true,
  exports: Object.assign(reservationsStub, { default: reservationsStub })
};

const test = require('node:test');
const assert = require('node:assert/strict');

const dialogue = require('../src/chat/dialogue');

function fakePool() {
  return { query: async () => [[]] };
}

test('greeting returns a handled reply with quick starters', async () => {
  const r = await dialogue.processMessage({ conversationId: 1, message: 'hello', pool: fakePool() });
  assert.equal(r.handled, true);
  assert.match(r.reply, /Welcome to Sergi/);
  assert.ok(Array.isArray(r.messages));
});

test('booking intent returns action book', async () => {
  const r = await dialogue.processMessage({ conversationId: 2, message: 'I want to book a room', pool: fakePool() });
  assert.equal(r.action, 'book');
});

test('unknown input triggers the fallback ladder', async () => {
  const id = 3;
  const r1 = await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  assert.equal(r1.intent, 'unknown');
  const r2 = await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  assert.equal(r2.intent, 'unknown');
  const r3 = await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  assert.equal(r3.needsHuman, true);
});

test('the fallback ladder hands off on the third consecutive miss', async () => {
  const id = 100;
  const r1 = await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  assert.equal(r1.intent, 'unknown');
  assert.equal(r1.needsHuman, false);
  const r2 = await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  assert.equal(r2.intent, 'unknown');
  assert.equal(r2.needsHuman, false);
  const r3 = await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  assert.equal(r3.intent, 'human');
  assert.equal(r3.needsHuman, true);
  assert.match(r3.handoffReason, /repeated_misunderstanding/);
});

test('human command starts a handoff when contact is missing', async () => {
  const r = await dialogue.processMessage({ conversationId: 4, message: 'I want to talk to a human', pool: fakePool() });
  // isGlobalCommand maps 'human' keyword; state has no contact, so pending handoff
  assert.ok(r.intent === 'human_pending' || r.intent === 'human');
});

test('reset clears state and greets', async () => {
  const id = 5;
  await dialogue.processMessage({ conversationId: id, message: 'blorple zzz', pool: fakePool() });
  const r = await dialogue.processMessage({ conversationId: id, message: 'reset', pool: fakePool() });
  assert.equal(r.intent, 'greeting');
});

test('lookup flow asks for missing reference and contact', async () => {
  const r = await dialogue.processMessage({ conversationId: 6, message: 'where is my booking', pool: fakePool() });
  assert.equal(r.intent, 'lookup_booking');
  assert.match(r.reply, /reference/);
});
