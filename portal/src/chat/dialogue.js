'use strict';

const { classify } = require('./nlu');
const replies = require('./replies');
const slots = require('./slots');
const lookupSkill = require('./skills/lookup');

const states = new Map();

function initialState() {
  return {
    locale: 'en',
    intent: null,
    slots: {},
    lastOfferedRooms: [],
    pendingConfirmation: null,
    misses: 0,
    reservationRef: null,
    handedOff: false
  };
}

function getState(conversationId) {
  const id = Number(conversationId);
  if (!states.has(id)) {
    states.set(id, initialState());
  }
  return states.get(id);
}

function resetState(conversationId) {
  states.delete(Number(conversationId));
}

const QUICK_STARTERS = [
  { label: 'Book a room', action: 'book' },
  { label: 'Room rates', action: 'text', text: 'What are your room rates?' },
  { label: 'Check-in & check-out', action: 'text', text: 'What time is check-in and check-out?' },
  { label: 'How to get here', action: 'text', text: 'How do I get to the resort from Palompon port?' },
  { label: 'Talk to the front desk', action: 'text', text: 'Can I talk to the front desk?' }
];

const OFFICE_HOURS = '08:00-20:00';
const SLA_MINUTES = 10;

function isGlobalCommand(text) {
  const t = (text || '').toLowerCase().trim();
  if (/\b(human|agent|front desk|staff|tao)\b/.test(t)) return 'human';
  if (/^\s*(cancel|never mind|stop|forget it|wag na)\s*$/i.test(t)) return 'cancel_flow';
  if (/\b(start over|reset|restart|begin again)\b/.test(t)) return 'reset';
  if (/\b(menu|what can you do|help|options|commands)\b/.test(t)) return 'menu';
  if (/\b(my booking|my reservation|reference)\b/i.test(t) || /SBR[-\s]?[A-Z0-9]{4,}/i.test(t)) return 'lookup_booking';
  return null;
}

function handleGlobal(state, command) {
  switch (command) {
    case 'human':
      // Contact capture: if we don't have a way to reply, ask first.
      if (!state.slots.guestName && !state.slots.guestEmail && !state.slots.guestPhone) {
        state.pendingHandoff = true;
        state.intent = 'human_pending';
        const answer = 'I can connect you to the front desk. Please share your name and one contact (email or phone) so they can reply.';
        return {
          intent: 'human_pending',
          confidence: 1,
          locale: state.locale,
          handled: true,
          reply: answer,
          action: null,
          messages: [replies.text(answer)],
          needsHuman: false,
          handoffReason: null,
          contact: null,
          priority: 0
        };
      }
      state.handedOff = true;
      state.intent = 'human';
      const priority = (state.intent === 'booking_problem' || state.intent === 'payment_status') ? 2 : (state.intent === 'group_event' ? 1 : 0);
      const contact = {
        name: state.slots.guestName || null,
        phone: state.slots.guestPhone || null,
        email: state.slots.guestEmail || null
      };
      const handoffMsg = 'I have passed this to the front desk. They reply within about 10 minutes during office hours (08:00-20:00). You can keep typing here and your messages are saved.';
      return {
        intent: 'human',
        confidence: 1,
        locale: state.locale,
        handled: true,
        reply: handoffMsg,
        action: null,
        messages: [replies.handoff(handoffMsg, `${SLA_MINUTES} minutes`, OFFICE_HOURS, null)],
        needsHuman: true,
        handoffReason: 'guest_requested_human',
        contact,
        priority
      };

    case 'reset':
      Object.assign(state, initialState());
      return {
        intent: 'greeting',
        confidence: 1,
        locale: state.locale,
        handled: true,
        reply: 'Hello! Welcome to Sergi\'s Beach Resort. I can help with check-in/check-out times, room rates, amenities, or booking a room. What would you like to know?',
        action: null,
        messages: [replies.text('Hello! Welcome to Sergi\'s Beach Resort. I can help with check-in/check-out times, room rates, amenities, or booking a room. What would you like to know?'),
          replies.quickReplies('How can I help?', QUICK_STARTERS)],
        needsHuman: false,
        handoffReason: null
      };

    case 'cancel_flow':
      state.intent = null;
      state.slots = {};
      state.pendingConfirmation = null;
      return {
        intent: 'menu',
        confidence: 1,
        locale: state.locale,
        handled: true,
        reply: 'No problem. Here is what I can help with.',
        action: null,
        messages: [replies.text('No problem. Here is what I can help with.'),
          replies.quickReplies('Choose an option:', QUICK_STARTERS)],
        needsHuman: false,
        handoffReason: null
      };

    case 'menu':
      return {
        intent: 'menu',
        confidence: 1,
        locale: state.locale,
        handled: true,
        reply: 'I can help with booking a room, checking rates and availability, check-in/check-out times, amenities, directions, and connecting you with the front desk.',
        action: null,
        messages: [replies.text('I can help with booking a room, checking rates and availability, check-in/check-out times, amenities, directions, and connecting you with the front desk.'),
          replies.quickReplies('Choose an option:', QUICK_STARTERS)],
        needsHuman: false,
        handoffReason: null
      };

    case 'lookup_booking':
      // Defer to the lookup flow below, which collects missing slots and queries.
      state.intent = 'lookup_booking';
      return null;

    default:
      return null;
  }
}

const ANSWERS = {
  greeting: 'Hello! Welcome to Sergi\'s Beach Resort. I can help with check-in/check-out times, room rates, amenities, or booking a room. What would you like to know?',
  checkin_times: 'Check-in is at 14:00. If you arrive earlier, we can store your luggage until your room is ready.',
  checkout_times: 'Check-out is at 12:00. Late check-out may be arranged with the front desk, subject to availability.',
  rates: 'Let me fetch our current rates.',
  amenities: 'We offer free Wi-Fi, beachfront access, free parking, an on-site restaurant, air-conditioned rooms with flat-screen TVs, and a 24-hour front desk. We do not have a swimming pool — the beach is the swimming area. Is there a specific amenity you would like to know about?',
  payment_how: 'We accept cash, GCash, Maya, bank transfer, and credit/debit cards. No prepayment is required to book online — the balance is settled at the front desk. If you have already sent a deposit, choose the deposit option when you book and enter the reference so we can verify it.',
  cancel_booking: 'Confirmed reservations can be cancelled online until the cutoff shown on your booking page (24 hours before check-in by default). If you have paid a deposit, the front desk will help with the refund. Would you like to cancel, or can I help with something else?',
  pet: 'Pet policies vary depending on the booking platform. Please message the front desk directly before arrival if you plan to bring a pet, so we can confirm what is allowed for your booking.',
  extras: 'Each room has a maximum capacity. If you need an extra bed or are bringing more guests than the room sleeps, let us know and we will check what is available.',
  transfer: 'The resort does not operate airport transfers. The front desk can help you arrange a tricycle or van from Palompon town or the port — please ask before you arrive with your ferry or flight details.',
  room_details: 'Let me list our rooms.',
  contact: 'Call or message the front desk at +63 905 618 3919, or email sergisresortandhotel@gmail.com. We are in Sitio Buaya, Barangay Sabang, Palompon, Leyte — about five minutes from the town proper.',
  thanks: 'You are welcome! We look forward to hosting you at Sergi\'s Beach Resort. Have a great day!',
  directions: 'We are in Sitio Buaya, Barangay Sabang, Palompon, Leyte — about five minutes from the town proper. Call +63 905 618 3919 for turn-by-turn directions.',
  island_trips: 'Kalanggaman Island trips and island-hopping can be arranged through our partner operators. Please share your preferred date and number of guests and I will connect you with the front desk.',
  local_info: 'The nearest ATM, pharmacy and market are in Palompon town proper, about five minutes away. Ask the front desk for current recommendations.',
  dining: 'Our on-site restaurant, Lutos Bar & Restaurant, serves Filipino dishes by the sea. Please ask the front desk for current hours and menu highlights.',
  policies: 'For our full stay policies (pets, smoking, children, cancellation, deposits), please see the policy section on our website or ask the front desk to confirm the details for your booking.',
  accessibility: 'Please let us know your accessibility needs and I will check with the front desk. Some rooms are on the ground floor.',
  weather: 'Leyte has a tropical climate. Please check a reliable forecast close to your travel date; sea conditions can affect island trips.',
  booking_status: 'I can check your booking status. Please share your reference and the email or phone used.',
  payment_status: 'I can check your payment balance. Please share your reference and the email or phone used.',
  group_event: 'For weddings and group events, please share the event type, preferred date, number of guests and your contact details and I will pass this to the front desk.',
  modify_booking: 'Changes to an existing booking are handled by the front desk. Please share your reference and what you would like to change.',
  booking_problem: 'I am sorry to hear that. Please share your reference and details and I will connect you with the front desk right away.'
};

async function liveAnswer(intent, pool) {
  if (!pool) return null;
  try {
    if (intent === 'rates' || intent === 'room_details') {
      const [rows] = await pool.query(
        'SELECT name, type, capacity, rate_per_night FROM rooms WHERE active = TRUE ORDER BY name'
      );
      if (!rows || rows.length === 0) return null;
      if (intent === 'room_details') {
        const lines = rows.map((r) => `${r.name} (${r.type}) — sleeps ${r.capacity}, from ₱${Number(r.rate_per_night).toLocaleString('en-PH')}/night`).join('\n');
        return `Here are our rooms:\n${lines}\nWould you like to check availability for specific dates?`;
      }
      const lines = rows.map((r) => `${r.name}: ₱${Number(r.rate_per_night).toLocaleString('en-PH')}/night (sleeps ${r.capacity})`).join('\n');
      return `Our current rates (base rates, before seasonal adjustments):\n${lines}\nAsk me for availability on specific dates for an exact quote.`;
    }
    if (intent === 'checkin_times') {
      const [rows] = await pool.query("SELECT setting_value FROM settings WHERE setting_key = 'check_in_time'");
      const v = (rows && rows[0] && rows[0].setting_value) || '14:00';
      return `Check-in is at ${v}. If you arrive earlier, we can store your luggage until your room is ready.`;
    }
    if (intent === 'checkout_times') {
      const [rows] = await pool.query("SELECT setting_value FROM settings WHERE setting_key = 'check_out_time'");
      const v = (rows && rows[0] && rows[0].setting_value) || '12:00';
      return `Check-out is at ${v}. Late check-out may be arranged with the front desk, subject to availability.`;
    }
    if (intent === 'contact') {
      const [rows] = await pool.query("SELECT content_key, content_value FROM site_content WHERE content_key IN ('phone_primary','email','contact_address')");
      const map = Object.fromEntries((rows || []).map((r) => [r.content_key, r.content_value]));
      const phone = map.phone_primary || '+63 905 618 3919';
      const email = map.email || 'sergisresortandhotel@gmail.com';
      const addr = map.contact_address || 'Sitio Buaya, Barangay Sabang, Palompon, Leyte';
      return `Call or message the front desk at ${phone}, or email ${email}. We are at ${addr} — about five minutes from the town proper.`;
    }
    if (intent === 'amenities') {
      return 'We offer free Wi-Fi, beachfront access, free parking, an on-site restaurant, air-conditioned rooms with flat-screen TVs, and a 24-hour front desk. We do not have a swimming pool — the beach is the swimming area.';
    }
  } catch (err) {
    return null;
  }
  return null;
}

let knowledgeCache = { rows: [], loadedAt: 0 };
const settingsCache = new Map();

async function loadKnowledge(pool) {
  if (!pool || typeof pool.query !== 'function') return knowledgeCache.rows;
  const now = Date.now();
  if (knowledgeCache.rows.length && now - knowledgeCache.loadedAt < 5 * 60 * 1000) {
    return knowledgeCache.rows;
  }
  try {
    const [rows] = await pool.query(
      'SELECT slug, category, question, answer, keywords, active FROM chat_knowledge WHERE active = TRUE'
    );
    knowledgeCache = { rows: rows || [], loadedAt: now };
  } catch (err) {
    // Older databases may not have the table yet; keep the stale cache.
  }
  return knowledgeCache.rows;
}

function matchKnowledge(rows, text) {
  const t = (text || '').toLowerCase();
  if (!t || !rows || !rows.length) return null;
  for (const r of rows) {
    const keys = String(r.keywords || '').toLowerCase().split(/[,;\s]+/).filter(Boolean);
    if (keys.some((k) => t.includes(k))) return r;
  }
  return null;
}

async function isSettingEnabled(pool, key) {
  if (!pool || typeof pool.query !== 'function') return false;
  const now = Date.now();
  const cached = settingsCache.get(key);
  if (cached && now - cached.loadedAt < 5 * 60 * 1000) {
    return cached.value === 'true' || cached.value === '1';
  }
  try {
    const [rows] = await pool.query('SELECT setting_value FROM settings WHERE setting_key = ?', [key]);
    const value = (rows && rows[0] && rows[0].setting_value) || '';
    settingsCache.set(key, { value, loadedAt: now });
    return value === 'true' || value === '1';
  } catch (err) {
    settingsCache.set(key, { value: '', loadedAt: now });
    return false;
  }
}

async function tryLlm(pool, message) {
  const apiKey = process.env.OPENAI_API_KEY || process.env.LLM_API_KEY;
  if (!apiKey) return null;
  const enabled = await isSettingEnabled(pool, 'chat_llm_enabled');
  if (!enabled) return null;
  const baseUrl = process.env.LLM_BASE_URL || 'https://api.openai.com/v1';
  const model = process.env.LLM_MODEL || 'gpt-4o-mini';
  try {
    const res = await fetch(`${baseUrl}/chat/completions`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Authorization: `Bearer ${apiKey}`
      },
      body: JSON.stringify({
        model,
        messages: [
          { role: 'system', content: "You are the assistant for Sergi's Beach Resort. Answer briefly and politely. If unsure, say you will connect the guest to the front desk." },
          { role: 'user', content: String(message || '') }
        ],
        max_tokens: 200
      })
    });
    if (!res.ok) return null;
    const data = await res.json();
    const text = data && data.choices && data.choices[0] && data.choices[0].message && data.choices[0].message.content;
    return text ? String(text).trim() : null;
  } catch (err) {
    return null;
  }
}

async function processMessage({ conversationId, message, pool }) {
  const state = getState(conversationId);
  const nlu = classify(message);
  state.locale = nlu.locale || state.locale;

  // Contact capture for a pending handoff.
  if (state.pendingHandoff) {
    state.pendingHandoff = false;
    const contactValue = slots.parseContact(nlu.text);
    let namePart = nlu.text;
    if (contactValue) namePart = namePart.replace(contactValue, '').trim();
    if (!namePart) namePart = 'Guest';
    state.slots.guestName = namePart;
    if (contactValue && contactValue.includes('@')) state.slots.guestEmail = contactValue;
    else if (contactValue) state.slots.guestPhone = contactValue;
    // Now complete the handoff.
    state.handedOff = true;
    state.intent = 'human';
    const contact = {
      name: state.slots.guestName,
      phone: state.slots.guestPhone || null,
      email: state.slots.guestEmail || null
    };
    const handoffMsg = 'I have passed this to the front desk. They reply within about 10 minutes during office hours (08:00-20:00). You can keep typing here and your messages are saved.';
    const result = {
      intent: 'human',
      confidence: 1,
      locale: state.locale,
      handled: true,
      reply: handoffMsg,
      action: null,
      messages: [replies.handoff(handoffMsg, `${SLA_MINUTES} minutes`, OFFICE_HOURS, null)],
      needsHuman: true,
      handoffReason: 'guest_requested_human',
      contact,
      priority: 0
    };
    return withIntent(result, nlu);
  }

  // Global commands take precedence.
  const global = isGlobalCommand(nlu.text);
  if (global) {
    state.misses = 0;
    const result = handleGlobal(state, global);
    if (result) {
      state.intent = result.intent;
      state.lastIntent = result.intent;
      return withIntent(result, nlu);
    }
  }

  const intent = nlu.intent;
  const confidence = nlu.confidence;

  // High confidence known answer
  const liveIntents = new Set(['rates', 'room_details', 'checkin_times', 'checkout_times', 'amenities', 'contact']);
  let answer = ANSWERS[intent];
  if (liveIntents.has(intent)) {
    const live = await liveAnswer(intent, pool);
    if (live) answer = live;
  }
  if (confidence >= 0.8 && answer) {
    state.misses = 0;
    state.intent = intent;
    const messages = [replies.text(answer)];
    // Add quick replies for greetings and menu-like answers
    if (intent === 'greeting') {
      messages.push(replies.quickReplies('How can I help?', QUICK_STARTERS));
    }
    let action = null;
    if (intent === 'book_room' || intent === 'check_availability') {
      action = 'book';
      messages.push(replies.quickReplies('Would you like to start a booking?', [
        { label: 'Book a room', action: 'book' },
        { label: 'Check rates', action: 'text', text: 'What are your room rates?' }
      ]));
    }
    const result = {
      intent,
      confidence,
      locale: state.locale,
      handled: true,
      reply: answer,
      action,
      messages,
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  // Booking intent with action
  if (intent === 'book_room' || intent === 'check_availability') {
    state.misses = 0;
    state.intent = intent;
    const parsedSlots = slots.parseSlots(nlu.text);
    if (parsedSlots.checkIn) state.slots.checkIn = parsedSlots.checkIn;
    if (parsedSlots.checkOut) state.slots.checkOut = parsedSlots.checkOut;
    if (parsedSlots.guests) state.slots.guests = parsedSlots.guests;
    const hasDates = !!(parsedSlots.checkIn && parsedSlots.checkOut);
    const answer = hasDates
      ? `Checking availability for ${parsedSlots.checkIn} to ${parsedSlots.checkOut} for ${parsedSlots.guests || 2} guest(s).`
      : 'Of course — I can take the booking right here. Tell me your dates and how many guests are staying.';
    const result = {
      intent,
      confidence: confidence || 0.9,
      locale: state.locale,
      handled: true,
      reply: answer,
      action: 'book',
      slots: parsedSlots,
      messages: [replies.text(answer),
        replies.quickReplies('Or tap to start:', [{ label: 'Book a room', action: 'book' }])],
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  // Lookup booking flow
  const parsedSlots = slots.parseSlots(nlu.text);
  if (intent === 'lookup_booking' || parsedSlots.reference) {
    state.misses = 0;
    state.intent = 'lookup_booking';
    if (parsedSlots.reference) state.slots.reference = parsedSlots.reference;
    if (parsedSlots.contact) state.slots.contact = parsedSlots.contact;
    const ref = state.slots.reference;
    const contact = state.slots.contact;
    if (!ref || !contact) {
      const asks = [];
      if (!ref) asks.push('your booking reference (e.g. SBR-...)');
      if (!contact) asks.push('the email or phone you booked with');
      const answer = `To look up your booking, please share ${asks.join(' and ')}.`;
      const result = {
        intent: 'lookup_booking',
        confidence: confidence || 0.9,
        locale: state.locale,
        handled: true,
        reply: answer,
        action: null,
        booking: null,
        slots: { reference: ref, contact },
        messages: [replies.text(answer)],
        needsHuman: false,
        handoffReason: null
      };
      return withIntent(result, nlu);
    }
    const { booking, error } = await lookupSkill.lookupBooking(ref, contact);
    if (error || !booking) {
      const answer = error || 'We could not find a booking with that reference and contact detail.';
      const result = {
        intent: 'lookup_booking',
        confidence: confidence || 0.9,
        locale: state.locale,
        handled: true,
        reply: answer,
        action: null,
        booking: null,
        slots: { reference: ref, contact },
        messages: [replies.text(answer)],
        needsHuman: false,
        handoffReason: null
      };
      return withIntent(result, nlu);
    }
    const answer = `Found it — ${booking.roomName}, ${booking.checkIn} to ${booking.checkOut}, ${booking.status}. Total ₱${booking.pricing.total}, paid ₱${booking.pricing.paid}, balance ₱${booking.pricing.balance}.`;
    const lookupMessages = [replies.text(answer),
      replies.quickReplies('What would you like to do?', [
        { label: 'Cancel this booking', action: 'cancel_booking', payload: ref },
        { label: 'Ask another question', action: 'text', text: 'I have another question.' }
      ])];
    if (await isSettingEnabled(pool, 'chat_csat_enabled')) {
      lookupMessages.push(replies.csat('Was this helpful?'));
    }
    const result = {
      intent: 'lookup_booking',
      confidence: confidence || 0.9,
      locale: state.locale,
      handled: true,
      reply: answer,
      action: null,
      booking,
      slots: { reference: ref, contact },
      messages: lookupMessages,
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  // Knowledge base (editable FAQ) — only consulted when NLU did not answer.
  const knowledgeRows = await loadKnowledge(pool);
  const knowledgeHit = matchKnowledge(knowledgeRows, nlu.text);
  if (knowledgeHit) {
    state.misses = 0;
    state.intent = 'knowledge';
    const messages = [replies.text(knowledgeHit.answer)];
    if (await isSettingEnabled(pool, 'chat_csat_enabled')) {
      messages.push(replies.csat('Was this helpful?'));
    }
    const result = {
      intent: 'knowledge',
      confidence: 0.9,
      locale: state.locale,
      handled: true,
      reply: knowledgeHit.answer,
      action: null,
      messages,
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  // Optional LLM fallback for unknown intents (disabled by default).
  const llmText = await tryLlm(pool, message);
  if (llmText) {
    state.misses = 0;
    state.intent = 'llm';
    const messages = [replies.text(llmText)];
    if (await isSettingEnabled(pool, 'chat_csat_enabled')) {
      messages.push(replies.csat('Was this helpful?'));
    }
    const result = {
      intent: 'llm',
      confidence: 0.7,
      locale: state.locale,
      handled: true,
      reply: llmText,
      action: null,
      messages,
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  // Fallback ladder for unknown / low confidence
  state.misses = (state.misses || 0) + 1;
  if (state.misses === 1) {
    const result = {
      intent: 'unknown',
      confidence: 0,
      locale: state.locale,
      handled: true,
      reply: 'I can help with that. Do you mean room availability, an existing booking, or something else?',
      action: null,
      messages: [replies.quickReplies(
        'I can help with that. Do you mean room availability, an existing booking, or something else?',
        [
          { label: 'Book a room', action: 'book' },
          { label: 'Check my booking', action: 'text', text: 'Where is my booking?' },
          { label: 'Talk to the front desk', action: 'text', text: 'Can I talk to the front desk?' }
        ]
      )],
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  if (state.misses === 2) {
    const result = {
      intent: 'unknown',
      confidence: 0,
      locale: state.locale,
      handled: true,
      reply: 'I am not sure I understood. Here are some things I can help with.',
      action: null,
      messages: [replies.quickReplies(
        'I am not sure I understood. Here are some things I can help with.',
        QUICK_STARTERS
      )],
      needsHuman: false,
      handoffReason: null
    };
    return withIntent(result, nlu);
  }

  // Third miss: hand off
  state.handedOff = true;
  state.intent = 'human';
  const result = {
    intent: 'human',
    confidence: 0,
    locale: state.locale,
    handled: true,
    reply: 'I have passed this to the front desk. They reply within about 10 minutes during office hours (08:00-20:00). You can keep typing here and your messages are saved.',
    action: null,
    messages: [replies.handoff(
      'I have passed this to the front desk. They reply within about 10 minutes during office hours (08:00-20:00). You can keep typing here and your messages are saved.',
      `${SLA_MINUTES} minutes`,
      OFFICE_HOURS,
      null
    )],
    needsHuman: true,
    handoffReason: 'repeated_misunderstanding',
    contact: (state.slots.guestName || state.slots.guestEmail || state.slots.guestPhone)
      ? { name: state.slots.guestName || null, phone: state.slots.guestPhone || null, email: state.slots.guestEmail || null }
      : null,
    priority: 0
  };
  state.misses = 0;
  return withIntent(result, nlu);
}

function withIntent(result, nlu) {
  if (result.intent == null) result.intent = nlu.intent;
  if (result.confidence == null) result.confidence = nlu.confidence;
  if (!result.slots) result.slots = slots.parseSlots(nlu.text);
  return result;
}

module.exports = {
  processMessage,
  getState,
  resetState
};
