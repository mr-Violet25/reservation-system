'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const { classify, detectLocale } = require('../src/chat/nlu');

test('detectLocale recognises Filipino hints', () => {
  assert.equal(detectLocale('magkano po ang room'), 'fil');
  assert.equal(detectLocale('salamat po'), 'fil');
  assert.equal(detectLocale('hello there'), 'en');
  assert.equal(detectLocale(''), 'en');
});

test('classify returns unknown for empty input', () => {
  const r = classify('');
  assert.equal(r.intent, 'unknown');
  assert.equal(r.confidence, 0);
});

test('classify recognises greetings and thanks', () => {
  assert.equal(classify('hello').intent, 'greeting');
  assert.equal(classify('hi there').intent, 'greeting');
  assert.equal(classify('thanks!').intent, 'thanks');
  assert.equal(classify('salamat').intent, 'thanks');
});

test('classify recognises booking and availability', () => {
  assert.equal(classify('I want to book a room').intent, 'book_room');
  assert.equal(classify('is there availability on Dec 20').intent, 'check_availability');
  assert.equal(classify('magkano po').intent, 'rates');
});

test('classify recognises check-in/out and contact', () => {
  assert.equal(classify('what time is check in').intent, 'checkin_times');
  assert.equal(classify('check-out time').intent, 'checkout_times');
  assert.equal(classify('how to contact you').intent, 'contact');
});

test('classify recognises booking lookup', () => {
  assert.equal(classify('my booking SBR-ABCD1234').intent, 'lookup_booking');
  assert.equal(classify('where is my reservation').intent, 'lookup_booking');
});

test('classify recognises human handoff keywords', () => {
  assert.equal(classify('I want to talk to a human').intent, 'human');
  assert.equal(classify('front desk please').intent, 'human');
});