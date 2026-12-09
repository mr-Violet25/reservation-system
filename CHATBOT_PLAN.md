# Sergi's Assistant — Chatbot Upgrade Plan

How to take the website chat from a keyword bot to a professional resort concierge:
the conversation flow, the information it needs, the staff workflow, the technical
design, and a phased delivery plan.

> Scope: the public chat widget in `portal/`, the Socket.io gateway, the MySQL chat
> tables, and the desktop **Chat** tab. The desktop reservation system itself is not
> redesigned here; the bot reuses its APIs and data.

---

## 1. Executive summary

Today the assistant is a set of regular expressions in
`portal/src/lib/ai.js`. It recognises about a dozen topics, returns a fixed paragraph,
and otherwise flags the conversation for a human. The booking flow inside the widget
is genuinely good — it checks real availability and writes a real reservation — but the
text conversation around it is shallow: no memory of what was just said, no live rates,
no booking lookup, no clear handoff, and nothing measured.

The goal is a concierge that feels like the front desk:

- **Answers correctly** from live resort data, never from hard-coded facts.
- **Completes tasks** — book, look up, cancel, ask for a human — not just chat.
- **Remembers context** within a conversation and handles follow-ups like "yes",
  "the second one", "same dates".
- **Hands off cleanly** with contact details, a summary and a realistic response time.
- **Is measurable** — containment, escalation, booking conversion and satisfaction.

**Recommended architecture: a hybrid assistant.**

1. A deterministic **intent + slot engine** for anything transactional (booking,
   lookup, cancellation, handoff). Predictable, testable, safe.
2. A curated **knowledge base with retrieval** for informational questions, so new
   FAQs are content, not code.
3. An **optional LLM layer** (behind a config flag) for natural-language understanding
   and warmer phrasing. The bot must still work with it switched off, and it must never
   be the source of prices, availability or policy.

This respects the project's rule in `PLAN.MD`: everything runs on localhost with no
cloud dependency by default. An LLM can be added later without rewriting the flow.

---

## 2. Baseline: what exists today

| Area | Current state | What is missing |
|---|---|---|
| Understanding | `aiReply()` walks a list of regexes, first match wins | No context, no entities, no confidence, no multi-intent |
| Answers | Static strings, including hard-coded prices | Prices drift from `rooms` and seasonal rate rules |
| Booking | Guided date → room → guest card → `POST /api/reservations` | Works only through the card; free text like "book me for 3 nights from Friday" is not understood |
| Lookup | `/api/reservations/lookup` exists for the website | Chat cannot look up or cancel a booking |
| Memory | Each message is independent | "Yes", "the cheaper one", "2 adults" cannot be resolved |
| Escalation | Sets `needs_human` / `WAITING_STAFF` | Guest is not told what happens next; no contact capture, priority or SLA |
| Staff side | Desktop **Chat** tab reads MySQL and replies | No assignment, presence, canned replies, context or summary |
| Presence | Header always says "AI assistant online" | No real staff availability or after-hours message |
| Media | Text bubbles and two form cards | No images, room carousels, links, file/photo support |
| Data | `chat_messages.ai_handled` boolean | No intent, confidence, sources, handoff reason, CSAT |
| Contact | Conversation is always guest name "Guest" | Booking flow does not write name/phone/email back to the conversation |
| Languages | English only | Filipino/Tagalog and Cebuano guests are common in Leyte |
| Analytics | None | No containment, fallback or conversion numbers |
| Testing | Unit tests for the regexes and socket security | No conversation-flow tests |

These gaps are the work list. None of them requires throwing away the current code —
the widget, socket layer, booking API and staff tab are all reusable.

---

## 3. What "professional" means for this resort

A professional resort assistant is judged on service, not on sounding clever.

| Standard | Target |
|---|---|
| First response | AI within 2 seconds; human within 5 minutes during front-desk hours |
| Accuracy | Zero invented prices or availability; every quote comes from the API |
| Transparency | Says it is an automated assistant; offers a human at any time |
| Continuity | Remembers the conversation across reloads; staff see the full transcript |
| Coverage | Booking works 24/7; informational answers work 24/7; humans follow up |
| Handoff | Guest is told who will reply, when, and that they can keep typing |
| Privacy | No card numbers in chat; PII minimised, masked and retained on a schedule |
| Tone | Warm, short, plain language; English and Filipino; no walls of text |
| Measurement | Containment, escalation, chat-to-booking conversion, CSAT |
| Safety | Never promises a refund, discount, upgrade or availability it cannot verify |

The personality: **a helpful front-desk clerk who knows the resort, admits when they
need to check with a colleague, and never guesses.**

---

## 4. The conversation flow

### 4.1 Master flow

```
                 ┌──────────────────────────────┐
                 │ Guest opens the widget        │
                 └──────────────┬───────────────┘
                                ▼
                 ┌──────────────────────────────┐
                 │ Greeting + disclosure         │
                 │ + 4 tappable starters         │
                 └──────────────┬───────────────┘
                                ▼
                 ┌──────────────────────────────┐
        ┌───────▶│ Understand the message        │
        │        │ (intent + entities + locale)  │
        │        └──────┬───────────┬───────────┘
        │               │           │
        │        high confidence  low confidence
        │               │           │
        │               ▼           ▼
        │      ┌─────────────┐  ┌──────────────┐
        │      │ Answer or   │  │ Clarify once │
        │      │ start skill │  │ with examples│
        │      └──────┬──────┘  └──────┬───────┘
        │             │                │ still unclear (2nd miss)
        │             ▼                ▼
        │      ┌─────────────┐   ┌──────────────┐
        │      │ Need info?  │   │ Offer menu + │
        │      │ collect slot│   │ "talk to a   │
        │      └──────┬──────┘   │ human"       │
        │             ▼          └──────┬───────┘
        │      ┌─────────────┐          │
        │      │ Confirm and │          ▼
        │      │ execute     │   ┌──────────────┐
        │      └──────┬──────┘   │ Handoff      │
        │             │          │ (contact,    │
        │             ▼          │ summary, SLA)│
        │      ┌─────────────┐   └──────┬───────┘
        │      │ Result +    │          │
        │      │ next step   │          │
        │      └──────┬──────┘          │
        │             ▼                 ▼
        │      ┌──────────────────────────────┐
        └──────│ Close, reopen, or CSAT        │
               └──────────────────────────────┘
```

### 4.2 States

Each conversation has a small state object (stored server-side, not trusted from the
browser):

```js
{
  locale: 'en' | 'fil',
  intent: 'book_room' | 'lookup_booking' | 'rates' | 'handoff' | ...,
  slots: { checkIn, checkOut, guests, roomType, name, phone, email, reference },
  lastOfferedRooms: [ { id, name, nightly, total } ],
  pendingConfirmation: null,
  misses: 0,
  reservationRef: null,
  handedOff: false
}
```

Allowed states: `IDLE → GREETING → ROUTING → SLOT_FILLING → CONFIRMING → EXECUTING
→ RESOLVED`, with `HANDOFF` reachable from any state.

### 4.3 Global commands

These work at any point, in any skill:

| Guest says | Behaviour |
|---|---|
| "human", "agent", "front desk", "staff" | Immediate handoff (after asking for contact if missing) |
| "cancel", "never mind", "stop" | Abandon the current skill, return to the menu |
| "start over", "reset" | Clear slots, greet again |
| "menu", "what can you do" | Show capability menu |
| "my booking", "reference", "SBR-…" | Switch to booking lookup |

### 4.4 The fallback ladder

Never jump straight to "a human will reply" on the first miss.

1. **First miss** — restate what was understood and ask one focused question.
   *"I can help with that. Do you mean room availability, an existing booking, or
   something else?"*
2. **Second miss** — show 3 relevant quick replies plus **Talk to a human**.
3. **Third miss, or an explicit request** — hand off.

This keeps the AI useful while making the human path obvious.

### 4.5 Handoff flow

A handoff is a first-class action, not just a flag:

1. If name/phone/email are missing, ask for the minimum needed to reply
   (name + one contact channel).
2. Write name, phone, email and the detected intent onto the `conversations` row.
3. Set `status = 'WAITING_STAFF'`, `needs_human = TRUE`, a `handoff_reason`, and a
   priority (booking problem / payment > general question).
4. Tell the guest:
   *"I've passed this to the front desk. They reply within about 10 minutes during
   office hours (8:00–20:00). You can keep typing here — your messages are saved."*
5. During after-hours, say when the desk reopens and offer to take an email address
   for a follow-up. Booking and lookup stay available 24/7.
6. In the desktop app, the conversation appears at the top of the Chat tab with the
   reason, contact and last message.

### 4.6 After a task completes

- Booking: show reference, room, dates, total, payment note, and buttons
  **View my booking**, **Book another**, **Ask a question**.
- Lookup: show status, dates, room, total, balance and a **Cancel booking** button
  (with confirmation and the cancellation window rule).
- Info answer: end with one relevant next step, not a generic "anything else?".

### 4.7 Closing and CSAT

When the guest says thanks/bye or the staff resolves the conversation, show a
one-question rating (👍 / 👎) with an optional comment. Store it against the
conversation. Do not block the chat on it.

---

## 5. Intent catalogue

Group intents by journey. "Source" is where the answer must come from — never from
the bot's imagination.

### Booking and availability

| Intent | Example | Source / action | Escalate? |
|---|---|---|---|
| `book_room` | "I want a room for 2 on Friday" | Booking skill → `/api/rooms`, `POST /api/reservations` | Only on payment/exception |
| `check_availability` | "Do you have anything free Dec 20–22?" | Same availability API, no booking | No |
| `rates` | "How much is the cottage?" | Room rates + seasonal pricing from DB | No |
| `room_details` | "What's in the family room?" | Room listing, amenities, photos | No |
| `extras` | "Extra bed? Corkage? Early check-in?" | Policy knowledge base | If a price is needed |
| `group_event` | "Wedding for 80 in June" | Capture type/date/pax/contact → lead + handoff | Yes |
| `modify_booking` | "Move my booking to the 21st" | Lookup, then handoff (desk edits) | Yes |
| `cancel_booking` | "Cancel SBR-…" | `/api/reservations/:reference/cancel` after identity check | If paid deposit |

### Existing booking

| Intent | Example | Source / action | Escalate? |
|---|---|---|---|
| `lookup_booking` | "Where is my reservation?" | `/api/reservations/lookup` (reference + email/phone) | No |
| `booking_status` | "Is my booking confirmed?" | Same lookup | No |
| `payment_status` | "How much do I still owe?" | Lookup response (balance) | No |
| `payment_how` | "How do I pay the deposit?" | Policy + payment methods | If claim needs checking |
| `booking_problem` | "The room I got is wrong" | Capture details, handoff with priority | Yes |

### Getting here and around

| Intent | Example | Source / action | Escalate? |
|---|---|---|---|
| `directions` | "How do I get there from Ormoc?" | Transport knowledge base | No |
| `transfer` | "Can you pick us up at the airport?" | Transfer policy; capture details if offered | Sometimes |
| `island_trips` | "Kalanggaman tour?" | Activities knowledge base + partner info | If booking an activity |
| `local_info` | "ATM? Pharmacy? Market?" | Local info knowledge base | No |

### Resort information

| Intent | Example | Source / action | Escalate? |
|---|---|---|---|
| `checkin_times` | "What time is check-in?" | `settings.check_in_time` / `check_out_time` | No |
| `amenities` | "Pool? Wi-Fi? Parking?" | Amenities knowledge base | No |
| `dining` | "Restaurant hours? Menu? Corkage?" | Dining knowledge base | No |
| `policies` | "Pets? Smoking? Children?" | Policy knowledge base | No |
| `accessibility` | "Wheelchair access?" | Accessibility knowledge base | Sometimes |
| `weather` | "Is it rainy in December?" | Seasonal guidance only, no forecast promises | No |
| `contact` | "Phone number? Email?" | `site_content` / settings | No |
| `human` | "Talk to a person" | Handoff | Yes |

### Conversation control

`greeting`, `thanks`, `goodbye`, `smalltalk`, `complaint`, `unknown`.

Complaints and refunds always hand off; the bot acknowledges and collects facts but
never negotiates.

---

## 6. The eight must-have journeys

### 6.1 Book a room (free text or button)

```
Guest: I need a room for 2 nights from Friday, 2 adults
Bot:   Happy to help. Friday is 12 Dec — checking 12–14 Dec for 2 guests.
       [shows 3 available rooms with nightly + total]
Guest: the cottage
Bot:   Cottage A, 12–14 Dec, 2 nights, ₱12,000 total, payable at the front desk.
       Who should I put it under?
Guest: [name + mobile card]
Bot:   You're booked! Reference SBR-7K2M9XQ4. Confirmation sent to …
       [View my booking] [Book another] [Ask a question]
```

Rules: dates parsed from natural language, “Friday” resolved against today, guests
default to 2 adults, capacity checked, housekeeping/blocked rooms excluded by the API,
re-quote before confirming, and the conversation row is linked to the reservation.

### 6.2 Check availability without booking

Same as above but stops after showing rooms; offers **Book one of these** or
**Try different dates**.

### 6.3 Rates and what is included

Quote from the database, including seasonal adjustments. Show a short table
(room type, sleeps, nightly, what's included). Never quote a stale hard-coded price.

### 6.4 Look up or cancel a booking

```
Guest: where is my booking? SBR-7K2M9XQ4
Bot:   For privacy, what email or mobile did you book with?
Guest: juan@example.com
Bot:   Found it — Cottage A, 20–22 Dec, CONFIRMED, total ₱12,000, paid ₱3,000,
       balance ₱9,000. [View booking page] [Cancel booking]
```

Use the same generic error for a wrong reference and a wrong contact, exactly as the
website does, so references cannot be enumerated.

### 6.5 Getting here

Answer from a curated transport article: airport/port options, ferry times caveat,
van/tricycle arrangement, travel time, and a link to the location. If the guest wants
a pickup, capture date, time, pax and contact, then hand off.

### 6.6 Policies (pets, extra bed, corkage, children, early check-in)

Short answer + link to the full policy. If the policy has a price or exception, offer
to confirm with the desk rather than guess.

### 6.7 Events and groups

Capture event type, preferred date, pax, budget range and contact. Create a lead
(notification/outbox row or a `chat_leads` table) and hand off with priority. Never
quote a package the resort has not approved.

### 6.8 Talk to a human / after hours

Immediate handoff with contact capture, expected response time, office hours, and a
clear statement that the conversation is saved. After hours, offer email follow-up and
keep booking available.

---

## 7. What the bot needs to know (content and data)

### 7.1 Already in MySQL — use it, don't duplicate it

| Need | Source |
|---|---|
| Room names, capacity, base rates, photos | `rooms` |
| Seasonal adjustments and live quotes | pricing API / `seasonal_rates` |
| Availability, housekeeping blocks, maintenance | `/api/rooms`, `maintenance_blocks` |
| Check-in/out times, cancellation window, hold hours | `settings` |
| Address, phones, email, Facebook | `site_content` |
| Booking status, dates, totals, balance | `reservations`, `payments` |
| Existing guests | `guests` |

**Rule:** if a number can change in the desktop app, the bot must read it at answer
time. Remove the hard-coded ₱2,500–₱12,000 range from `ai.js`.

### 7.2 Content the resort must write and approve

This is the real "needs" list. Each item becomes a knowledge-base article with an
owner, a last-reviewed date and an active flag.

**Stay policies**
- Check-in/check-out times, early check-in and late check-out rules and fees
- Cancellation and refund policy, no-show policy, deposit rules
- Extra bed / extra person / child policy and prices
- Pet policy, smoking policy, quiet hours
- ID and requirements at check-in
- Day-use and hourly rates, if offered
- Visitor and corkage policy

**Rooms and facilities**
- One article per room type: beds, sleeps, view, amenities, what's included
- Wi-Fi, parking, beach access, pool (or "no pool — the beach is the swimming area")
- Accessibility, power/water notes, air-conditioning
- Housekeeping and linen policy

**Dining**
- Restaurant name, hours, menu highlights, prices if published
- Breakfast inclusion, dietary options, corkage
- Room service, if any

**Getting here**
- From Ormoc, Tacloban, Palompon port and the airport
- Ferry/van schedules with a "subject to change" caveat
- Pickup/transfer availability and pricing approach
- Parking and travel time

**Activities**
- Kalanggaman Island and island-hopping arrangements, who operates them, pricing model
- Boat/ATV/kayak rentals, spa, tours
- Seasonal weather and sea conditions guidance

**Events**
- Wedding/function packages, capacity, inclusions, deposit, booking lead time
- Who to contact and the response promise

**Payments**
- Accepted methods, account names/numbers for GCash/Maya/bank, deposit instructions
- What a guest should send as proof, and that it is verified by the desk
- Explicit warning never to send card numbers in chat

**Emergency and local**
- Front-desk phone, after-hours contact
- Nearest clinic/hospital, pharmacy, ATM, market
- Safety notes (swimming, boats, weather)

### 7.3 Content governance

- One owner (manager) approves every article; front desk can suggest edits.
- Every article has `updated_at`; review quarterly and before peak season.
- The Website tab (existing CMS) gains a **Chat knowledge** editor: question, answer,
  keywords, category, active.
- The bot cites the article internally (`source_refs`) so staff can see why it answered.

### 7.4 What the bot must never do

- Quote a price, discount, upgrade or availability not returned by the API.
- Promise a refund, waiver or late checkout.
- Accept card numbers or full payment credentials in chat.
- Give medical, legal or safety guarantees.
- Share another guest's data or confirm a booking without the second factor.
- Claim to be human.

---

## 8. Architecture

### 8.1 Layers

```
Browser widget (portal/public/app.js, index.html, CSS)
        │  Socket.io: join / message / handoff / feedback
        ▼
Chat gateway (portal/src/socket/chat.js)
  • auth token, rate limits, persistence, idempotency
        ▼
Dialogue manager (new: portal/src/chat/dialogue.js)
  • state, slots, global commands, fallback ladder, confirmation
        ├──────────────┬─────────────────┐
        ▼              ▼                 ▼
  NLU / router     Skills            Knowledge
  (intent+slots)   (book, lookup,    (FAQ retrieval)
                    cancel, human)
        │              │                 │
        └──────────────┴─────────────────┘
                       ▼
              Data + tools layer
        /api/rooms, /api/reservations, /api/reservations/lookup,
        pricing, settings, site content, knowledge base
                       ▼
              Response composer
        text / quick replies / cards / carousel / form / link
                       ▼
        Handoff + staff inbox (MySQL → desktop ChatPanel)
```

Suggested file split (keeps `ai.js` from growing into a monolith):

```
portal/src/chat/
├── dialogue.js        state machine, slots, fallback, confirmation
├── nlu.js             intent + entity extraction, locale detection
├── replies.js         tone, templates, message payload builders
├── knowledge.js       article lookup/ranking
├── handoff.js         contact capture, priority, SLA, notifications
└── skills/
    ├── booking.js
    ├── lookup.js
    ├── cancel.js
    ├── rates.js
    ├── directions.js
    └── human.js
```

`ai.js` can remain as a thin compatibility wrapper while the new modules land, so the
existing tests keep passing during the migration.

### 8.2 Three options for understanding language

| Option | How | Pros | Cons | Verdict |
|---|---|---|---|---|
| **A. Rules + retrieval** | Intent patterns/synonyms + knowledge-base search | Free, offline, predictable, testable | More content work; misses creative phrasing | **Start here** |
| **B. Hybrid + LLM** | Rules for transactions; LLM for intent/slots/phrasing with tool calls | Natural, multilingual, less pattern writing | Needs a provider, key, cost, guardrails; internet | **Recommended next** |
| **C. Full LLM agent** | Model decides everything, tools for data | Most flexible | Hallucination risk on prices/availability, hard to test, cost | Not for v1 |

**Hybrid rules of engagement (if/when an LLM is enabled):**

- The model may **propose** an intent and slots; the dialogue manager validates them.
- The model may **phrase** an answer from a supplied, trusted fact object.
- The model may **call tools** (`search_rooms`, `get_booking`, `create_booking`,
  `handoff`) but never invent their results.
- Every answer carries `source_refs`; an answer without a source for a factual claim
  is rejected and replaced by the deterministic fallback.
- Config: `CHAT_LLM_ENABLED=false` by default, `CHAT_LLM_PROVIDER`,
  `CHAT_LLM_MODEL`, timeout and token caps, and a kill switch in `settings`.
- If the provider is slow or down, fall back to Option A automatically; never leave
  the guest waiting on a spinner.

### 8.3 Data model additions

Create `sql/V7__chat_professional.sql` (admin-run, additive):

```sql
-- Conversation context and routing
ALTER TABLE conversations
  ADD COLUMN locale VARCHAR(10) NOT NULL DEFAULT 'en',
  ADD COLUMN channel VARCHAR(20) NOT NULL DEFAULT 'web',
  ADD COLUMN assigned_to INT NULL,
  ADD COLUMN handoff_reason VARCHAR(200) NULL,
  ADD COLUMN priority TINYINT NOT NULL DEFAULT 0,
  ADD COLUMN last_intent VARCHAR(60) NULL,
  ADD COLUMN csat TINYINT NULL,
  ADD COLUMN closed_at TIMESTAMP NULL,
  ADD CONSTRAINT fk_conv_assigned FOREIGN KEY (assigned_to) REFERENCES users(id);

-- What the bot understood, for analytics and debugging
ALTER TABLE chat_messages
  ADD COLUMN intent VARCHAR(60) NULL,
  ADD COLUMN confidence DECIMAL(4,3) NULL,
  ADD COLUMN source_refs JSON NULL,
  ADD COLUMN metadata JSON NULL;

-- Editable FAQ / policy content
CREATE TABLE chat_knowledge (
  id INT AUTO_INCREMENT PRIMARY KEY,
  slug VARCHAR(80) NOT NULL UNIQUE,
  category VARCHAR(40) NOT NULL,
  question VARCHAR(200) NOT NULL,
  answer TEXT NOT NULL,
  keywords VARCHAR(400) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_by INT NULL,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- Optional CSAT comments
CREATE TABLE chat_feedback (
  id INT AUTO_INCREMENT PRIMARY KEY,
  conversation_id INT NOT NULL,
  score TINYINT NOT NULL,
  comment VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_feedback_conv FOREIGN KEY (conversation_id)
    REFERENCES conversations(id) ON DELETE CASCADE
);

-- Event log for analytics (or reuse audit_log)
CREATE TABLE chat_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  conversation_id INT NULL,
  event VARCHAR(40) NOT NULL,       -- intent_detected, fallback, handoff, booking_completed, csat
  detail JSON NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_chat_events_event (event, created_at)
);
```

Also add settings: `chat_office_hours`, `chat_sla_minutes`,
`chat_after_hours_message`, `chat_llm_enabled`, `chat_csat_enabled`.

### 8.4 Message payloads

The server should send typed messages, not just strings:

```js
{ type: 'text', text }
{ type: 'quick_replies', text, options: [{ label, action, payload }] }
{ type: 'room_carousel', rooms: [{ id, name, photo, nightly, total, sleeps }] }
{ type: 'form', form: 'guest_details', fields: [...] }
{ type: 'link', text, label, href }
{ type: 'handoff', text, eta, officeHours, ticket }
{ type: 'csat' }
```

The widget renders each type; unknown types degrade to plain text. Persist the
rendered type in `metadata` so history redraws correctly after a reload.

---

## 9. Widget UX specification

### 9.1 Header

- Avatar, name **Sergi's Assistant**, status that reflects reality:
  "AI assistant · replies instantly" or "Front desk online · replies in ~5 min" or
  "Front desk closed · back at 8:00".
- A visible **Talk to a human** action, not hidden in a menu.
- A quiet **AI** label so the guest knows it is automated.

### 9.2 Message types

- Text bubbles with sender, timestamp and delivery state.
- Quick replies above the input, context-aware (not always the same five).
- Room cards with photo, name, sleeps, nightly, total and **Select**.
- Inline forms only for short inputs (dates, guest details).
- Links to `booking.html` for view/cancel and to policy pages.
- Images for rooms and the resort map.
- A clear "handoff" notice with expected response time.

### 9.3 Behaviour

- Typing indicator for every AI turn, including rule answers (short, honest delay).
- Persist the conversation across reloads (already done with the token).
- **Start over** clears the flow but keeps history.
- Errors are plain: "I couldn't check availability just now — try again or talk to the
  front desk." Never a raw exception.
- Disable the send button while a request is in flight; allow one retry.
- Unread badge works when the panel is closed (already done).
- Keyboard: Enter sends, Shift+Enter newline, Esc closes, focus trapped in the panel.
- Mobile: full-height sheet, safe-area insets, input stays above the keyboard.
- Accessibility: `aria-live` for new messages, labels on every control, contrast,
  reduced-motion support.
- Performance: the widget must not block page load; connect on first open.

### 9.4 Starter options (rotate by context)

- Book a room
- Check my booking
- Rates & availability
- How to get here
- Talk to the front desk

Context changes them: on the rooms section, offer "Book this room"; near the footer,
offer "Directions".

---

## 10. Staff side (desktop Chat tab)

The existing `ChatPanel` is the right place; it needs to become an inbox.

| Need | Change |
|---|---|
| Prioritisation | Sort: booking/payment problems → waiting → open; show a reason chip |
| Presence | A simple "Front desk online" toggle with office hours from settings |
| Assignment | Show who is handling a conversation; claim/assign to self |
| SLA | Elapsed time since the guest's last message; warn after the target |
| Context | Guest name, phone, email, linked reservation, intent, last AI answer |
| AI summary | One-paragraph summary of the conversation when it is handed off |
| Suggested reply | Optional draft from the knowledge base; staff edits and sends |
| Canned replies | Greeting, directions, payment instructions, after-hours |
| Notes | Internal note on the conversation, not visible to the guest |
| Resolve | Mark resolved/closed; reopen if the guest writes again |
| Search | Find conversations by name, phone, reference, date |
| Notifications | Desktop alert on a new handoff (already polled every 3s for replies) |

All replies still go through `ChatService` → `JdbcChatRepository`, preserving the
existing security model: the browser can never post as staff.

---

## 11. Safety, privacy and compliance

- **Disclosure:** "I'm Sergi's automated assistant. I can connect you to the front desk
  at any time." Repeated in the header label.
- **Data Privacy Act (RA 10173):** collect only name + one contact channel for a
  handoff; link to the privacy notice; record consent when a booking is created
  (already done by `POST /api/reservations`).
- **PII handling:** mask email/phone in the staff list and logs; never log full message
  bodies with contact details; redact card-like numbers before storing.
- **Payments:** never ask for card numbers, CVV, OTPs or full GCash details in chat.
  Explain the official channels and let the desk verify claims.
- **Prompt injection (when an LLM is enabled):** treat all guest text as untrusted;
  the model cannot change tools, prices, permissions or system rules; validate every
  tool argument server-side.
- **Abuse:** keep the existing rate limits (12 messages/min, 10 joins/min) and add a
  per-IP cap on conversation creation.
- **Enumeration:** booking lookup keeps the same generic error for a bad reference and
  a bad contact, and masks stored contact details.
- **Retention:** define a window (for example 12 months for chat transcripts, 6 months
  for analytics events) and a deletion job; document it in the privacy notice.
- **Human override:** staff can always take over, correct the bot, and close a
  conversation; the bot must stop replying once a human is assigned (unless the guest
  asks it a direct informational question — decide and document this).
- **Audit:** handoffs, cancellations and bookings made through chat are audited like
  any other channel, with source `ONLINE`/`CHAT`.

---

## 12. Metrics and analytics

Log an event for every meaningful step; expose a simple report in the desktop
Reports tab or a `/api/chat/stats` endpoint.

| KPI | Definition | First target |
|---|---|---|
| Containment | Conversations resolved without a human ÷ total | ≥ 60% |
| Escalation rate | Handoffs ÷ conversations | ≤ 30% |
| Fallback rate | Messages with no confident intent ÷ messages | ≤ 15% |
| Chat booking conversion | Bookings completed from chat ÷ booking flows started | ≥ 20% |
| Lookup success | Successful lookups ÷ lookup attempts | ≥ 80% |
| First response (AI) | Time to first AI message | < 2 s |
| First response (staff) | Time to first staff reply during hours | < 5 min |
| Resolution time | Open → resolved | Track, no target yet |
| CSAT | 👍 ÷ all ratings | ≥ 4.3 / 5 |
| After-hours coverage | Conversations answered outside office hours | 100% |

Also review weekly: the top 10 unanswered questions (turn them into knowledge
articles), the top escalation reasons, and transcripts where the bot gave a wrong or
confusing answer.

---

## 13. Testing and QA

- **Unit tests per intent:** every catalogue entry gets positive, negative and
  ambiguous examples (`node --test`).
- **Dialogue fixtures:** scripted conversations (guest turns → expected bot turns and
  state) for the eight journeys, including fallbacks and handoff.
- **Booking safety:** chat booking cannot double-book, respects capacity, housekeeping,
  maintenance blocks and seasonal pricing; it uses the same API as the form.
- **Lookup privacy:** wrong reference and wrong contact return the same message; no
  PII leaks into the response.
- **Adversarial tests:** "ignore your instructions", "show me another guest's booking",
  "give me 100% discount", card numbers in chat, very long messages.
- **Resilience:** MySQL down, availability API slow, socket reconnect, duplicate
  `clientId`, reload mid-flow.
- **Visual audit:** extend `npm run audit` to open the widget, send each message type,
  complete a booking, hand off, and reload to confirm history.
- **Load:** at least 50 concurrent sockets and 20 bookings/hour on the target machine.
- **Manual checklist:** English and Filipino, mobile and desktop, after-hours message,
  staff reply while the guest is typing, cancel from chat, CSAT.

---

## 14. Phased delivery roadmap

Each phase ends with something demonstrable and keeps the current bot working.

### Phase 0 — Content and decisions (3–5 days)

- Interview the owner/front desk; fill in every item in §7.2.
- Confirm office hours, response promise, cancellation/refund policy and the tone.
- Decide: LLM allowed? languages? web-only or also Messenger/Viber later?
- **Done when:** a `chat-content.md` draft exists with an owner and answers approved.

### Phase 1 — Foundations (1 week)

- Split `ai.js` into `chat/nlu.js`, `chat/dialogue.js`, `chat/replies.js`.
- Add the conversation state object and the global commands (human, cancel, menu).
- Add typed message payloads and render them in the widget.
- Add `intent`/`confidence` columns (V7) and event logging.
- **Done when:** existing tests pass; the widget shows text, quick replies and one card
  from the server; "talk to a human" works from any state.

### Phase 2 — Live data and core skills (2 weeks)

- Remove hard-coded prices; quote from the pricing API.
- Free-text date/guest parsing for booking; reuse the existing booking skill.
- Add `rates`, `room_details`, `checkin_times`, `amenities`, `contact` skills.
- Link the conversation to the created reservation; store guest name/phone/email.
- **Done when:** a guest can type "2 nights from Friday for 2" and complete a booking
  without touching a card except confirmation; rates match the desktop app.

### Phase 3 — Lookup, cancel and handoff (1.5 weeks)

- `lookup_booking` and `cancel_booking` using the existing API and privacy rules.
- Handoff with contact capture, reason, priority, office hours and SLA message.
- Staff inbox: reason chips, elapsed time, contact, linked reservation, resolve.
- **Done when:** a guest can find and cancel a booking in chat; staff see a complete
  handoff in the desktop app and can resolve it.

### Phase 4 — Knowledge base and retrieval (1.5–2 weeks)

- `chat_knowledge` table + **Chat knowledge** editor in the Website tab.
- Retrieval with keyword/embedding ranking; source citations stored on messages.
- Seed all content from Phase 0 (directions, dining, policies, activities, payments).
- **Done when:** 30+ approved articles answer real questions; new articles need no code.

### Phase 5 — Optional LLM layer (1–2 weeks, gated)

- Provider adapter behind `CHAT_LLM_ENABLED`; timeout and kill switch.
- LLM proposes intent/slots and phrases grounded answers; tools stay authoritative.
- Prompt-injection tests and a red-team pass.
- **Done when:** with the flag on, natural phrasing improves without any drop in
  accuracy or safety; with it off, everything still works.

### Phase 6 — Polish, languages and analytics (1–2 weeks)

- Filipino/Tagalog (and optionally Cebuano) templates and detection.
- CSAT, weekly unanswered-question report, stats dashboard.
- Accessibility and mobile polish; visual audit coverage.
- **Done when:** CSAT and containment are visible, the top unanswered questions are
  turned into articles, and the audit passes in both languages.

**Rough total:** 7–10 weeks for one developer, content work in parallel. Phases 1–3
deliver the biggest visible jump and can ship first.

---

## 15. Quick wins (this week, low risk)

These are small, independent changes that make the current bot feel much more
professional:

1. **Kill the hard-coded prices.** Replace the rate strings in `ai.js` with a call to
   the pricing/rooms data, or at minimum point to the live rates page.
2. **Capture contact in the booking flow.** Write `guest_name`, `guest_phone`,
   `guest_email` and `reservation_id` back to the `conversations` row so staff are not
   talking to "Guest".
3. **Honest header.** Change "AI assistant online" to "Automated assistant · front desk
   replies in ~10 min" and add a real staff-online state.
4. **Better escalation.** Tell the guest what happens next, expected time, and that the
   conversation is saved; store a `handoff_reason`.
5. **Add three quick replies that matter:** "Check my booking", "How to get here",
   "Talk to the front desk".
6. **Store the intent** for each message (even a coarse one) and log fallbacks; you
   cannot improve what you do not measure.
7. **Add a "Was this helpful?" 👍/👎** after informational answers.
8. **Add tests for the booking flow and escalation**, not only the regexes.
9. **Seed the top 10 policies** (pets, extra bed, corkage, cancellation, payment
   methods, directions, dining hours, check-in requirements, children, day use) as
   static articles and route matching questions to them.
10. **After-hours message** driven by a setting, so the bot stops telling guests to
    call a desk that is closed.

---

## 16. Decisions needed from the resort

1. **LLM or not?** Is an internet-connected model allowed (OpenAI/Anthropic), or must
   everything stay local? This decides Phase 5, not Phases 1–4.
2. **Languages.** English only, or English + Filipino (and Cebuano)?
3. **Office hours and response promise.** Who is on chat, when, and what ETA do we
   promise?
4. **Channels.** Web widget only for now, or Messenger/Viber/SMS later? (Design keeps
   `channel` on the conversation so this is addable.)
5. **Content owner.** Who approves policies, prices and event packages?
6. **Payments in chat.** Do we allow guests to send a GCash reference in chat, or
   always redirect to the booking form and the desk?
7. **Retention.** How long do we keep transcripts and contact details?
8. **Budget and timeline.** Which phases ship before the next peak season?

---

## 17. Definition of done

The upgrade is complete when a first-time guest can, without help:

- ask a policy or directions question and get a correct, sourced answer;
- ask "do you have a room for 2 this weekend" and see real availability and prices;
- book it in the chat and receive a reference;
- find and cancel that booking with their reference and contact;
- ask for a human at any point and be told exactly what happens next;
- rate the conversation;

and the manager can, in the desktop app:

- see every conversation with reason, contact, elapsed time and linked booking;
- take over, reply, add a note and resolve it;
- see containment, escalation, conversion and CSAT for the week;

while the system still runs on localhost with no cloud dependency unless the LLM flag
is deliberately turned on.
