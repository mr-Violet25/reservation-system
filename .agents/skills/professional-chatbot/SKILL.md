---
name: professional-chatbot
description: Use when designing or implementing a professional website chatbot — NLU, dialogue state machine, typed reply payloads, slot filling, booking lookup, human handoff, fallback ladder, and socket integration. Triggers for requests such as Build a professional chatbot; Add a chatbot to the website; Improve chatbot replies; Add human handoff; Add booking lookup to chat; Make the chatbot production-ready.
license: none
metadata:
  author: PurpleDev
  version: 1.0.0
---

# Professional Website Chatbot

A professional chatbot is not a single function. It is a small system with clear
boundaries: **pure NLU**, **slot extraction**, **typed reply payloads**, a
**dialogue state machine**, **skill modules** for side effects, and a **transport
layer** that persists and broadcasts. Keep these separate so each part is
testable on its own.

This skill describes the architecture used in this repository
(`portal/src/chat/*`, `portal/src/socket/chat.js`). Reuse it when adding or
extending the chatbot.

## 1. Module layout

```
portal/src/chat/
  nlu.js        # pure: text -> { intent, confidence, locale, text }
  slots.js      # pure: text -> structured slots (dates, guests, reference, contact)
  replies.js    # pure: builders for typed UI payloads
  dialogue.js   # state machine: (conversationId, message, pool) -> result
  skills/       # side-effect modules (DB lookups, availability)
    lookup.js
```

Rules:

- `nlu.js` and `slots.js` must have **no** DB, socket, or I/O access. They are
  pure functions and are unit tested directly.
- `replies.js` only builds JSON payloads; no logic.
- `dialogue.js` owns conversation state and orchestration; it calls skills and
  `liveAnswer` for data.
- Skills wrap repository/route helpers and return `{ data }` or `{ error }`.
- The transport (`socket/chat.js`) handles auth, rate limits, persistence,
  transactions, and broadcasting. It never decides replies.

## 2. NLU (first-match, ordered by specificity)

- Detect locale first (e.g. Tagalog hints -> `fil`) so replies can be localized.
- Keep an ordered array of `{ intent, confidence, re }`. First match wins.
- Put specific patterns before generic ones (e.g. `cancel_booking` before
  `cancel_flow`, `lookup_booking` before `booking_status`).
- Return `{ intent: 'unknown', confidence: 0, locale, text }` when nothing
  matches. Never throw.
- Normalize input: lowercase, trim. Test empty string.

Anti-patterns: regex that is too broad (`/\b(book)\b/` matching "booking"), or
DB calls inside NLU.

## 3. Slot extraction

- Dates: support `today`, `tomorrow`, ISO, `Dec 20`, weekday names. Resolve
  relative to a base date; roll the year forward when the date is in the past.
- Guests: `\d+\s*(guest|person|pax|tao)` and `for \d+`.
- Nights: `\d+\s*nights?` -> derive checkout from check-in.
- Booking reference: `SBR[-\s]?[A-Z0-9]{4,}` normalized (uppercase, no spaces).
- Contact: email regex first, then PH phone (`+63/0 9xxx xxx xxxx`).
- Always return an object; missing fields are simply absent. Never throw.

## 4. Typed reply payloads

Use a small set of payload types so the frontend renders rich UI deterministically:

- `text` — plain message
- `quick_replies` — buttons that send text or trigger actions
- `room_carousel` — room cards
- `form` — inline input form
- `link` — labeled URL
- `handoff` — staff handoff notice with ETA/office hours/ticket
- `csat` — satisfaction prompt

Every assistant turn should carry `intent`, `confidence`, `locale`, `handled`,
`reply`, `action`, `messages`, `needsHuman`, `handoffReason`. Optional:
`slots`, `booking`, `contact`, `priority`.

## 5. Dialogue state machine

State per conversation (in-memory `Map`, keyed by conversation id):

```
{ locale, intent, slots, lastOfferedRooms, pendingConfirmation,
  misses, reservationRef, handedOff, pendingHandoff }
```

Processing order in `processMessage`:

1. Contact capture for a pending handoff (complete it once contact is given).
2. Global commands take precedence: `human`, `reset`, `cancel_flow`, `menu`,
   `lookup_booking`. Reset `misses` on any global command.
3. High-confidence known answer (>= 0.8) -> answer from `ANSWERS` or `liveAnswer`,
   attach quick replies for greeting/booking intents.
4. Booking/availability intent -> parse slots, return `action: 'book'`.
5. Lookup-booking flow -> collect missing reference/contact, then call the
   lookup skill and render the booking summary.
6. Fallback ladder for unknown/low confidence:
   - miss 1: clarify ("Did you mean availability, booking, or something else?")
   - miss 2: show the menu (quick starters)
   - miss 3: hand off to a human with reason `repeated_misunderstanding`

Always return a result object; never let an exception escape to the socket layer
(catch in skills and `liveAnswer`).

## 6. Human handoff

- Trigger: explicit `human`/`agent`/`front desk` request, or 3rd miss.
- If no contact is captured yet, set `pendingHandoff = true` and ask for name +
  one contact (email or phone) before completing the handoff.
- On handoff: set conversation status to `WAITING_STAFF`, `needs_human = TRUE`,
  store `handoff_reason`, `priority`, and contact fields (COALESCE so existing
  values are not overwritten).
- Priority: payment/booking problems = 2, group events = 1, else 0.
- Tell the guest the SLA (e.g. "reply within 10 minutes during 08:00-20:00")
  and that messages are saved.
- Staff reply pump polls MySQL for new staff messages and pushes them into the
  guest's room (desktop app writes directly to MySQL).

## 7. Live data answers

- `liveAnswer(intent, pool)` queries the DB for rates, rooms, check-in/out times,
  contact info. Return `null` on error so the static `ANSWERS` fallback is used.
- Never let a DB error propagate; log and fall back.
- Keep queries read-only and cheap.

## 8. Skills

- `skills/lookup.js` wraps `reservations.findBooking` + `bookingView`. Returns
  `{ booking }` or `{ error }`. Dialogue calls it only when both reference and
  contact are present.
- Add a new skill file per capability (availability, pricing). Keep DB access
  out of dialogue.

## 9. Transport (socket/chat.js)

- Auth: conversation owned by a random access token created at join; `findConversation`
  returns null on token mismatch. Never trust client-supplied sender type/name.
- Rate limit joins and messages separately.
- Idempotency: `client_message_id` unique key; duplicate sends are no-ops.
- Schema gate: check required columns exist before enabling chat; disable with a
  clear log line instead of falling back to unauthenticated reads.
- Transaction: lock the conversation row first (`UPDATE ... SET updated_at`),
  then insert guest message, run dialogue, insert AI reply, update conversation.
- Roll back on any error; handle `ER_DUP_ENTRY` silently.
- Broadcast the guest message + AI reply + metadata to the room.

## 10. Testing

- Unit test `classify` and `detectLocale` with representative phrases (EN + FIL).
- Unit test every slot parser, including edge cases (past dates, no match).
- Unit test dialogue flows with a fake pool (stub `pool.query`).
- Keep NLU/slots pure so tests need no DB.

## 11. Professional touches

- Quick starters on greeting and after cancellations.
- Fallback ladder instead of "I don't understand" loops.
- Locale detection for bilingual guests.
- CSAT prompt after resolution.
- Office hours + SLA in handoff messages.
- Never echo secrets or internal errors to the guest.
- Guided messages (from booking widget) are stored without an AI reply.

## Checklist for a new chatbot feature

- [ ] NLU pattern added with appropriate specificity and confidence
- [ ] Slot parser updated if new entities are needed
- [ ] Reply payload type exists or reused
- [ ] Dialogue branch handles the intent and updates state
- [ ] Skill module added for any DB access
- [ ] `liveAnswer` updated if a DB-backed answer is needed
- [ ] Handoff path considered (when should a human take over?)
- [ ] Unit tests for NLU + slots + dialogue flow
- [ ] Transport unchanged unless new broadcast fields are needed
- [ ] No secrets or stack traces leaked to the client
EOF
