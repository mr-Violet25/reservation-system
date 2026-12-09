# Enhancement Plan — Sergi's Beach Resort Reservation System

> Living document. Update as items land. Last updated: 2026-12-09.

## 0. How to use this plan

- Items are tagged **P0** (do now), **P1** (next sprint), **P2** (later), **P3** (nice-to-have).
- Each item states the *problem*, the *change*, the *files touched*, and the
  *done criteria*. Nothing here is implemented yet; this is the backlog.
- Respect the fixed decisions in `PLAN.MD` §2 (Java 17 + Swing, MySQL 8, plain
  JDBC, Node portal, no cloud). Do not add dependencies without asking.
- Every schema change is a new numbered migration (`sql/V9__...sql`), never an
  edit to an applied file. See `COLLABORATOR.md`.

## 1. Current state (summary)

| Area | Status |
|---|---|
| Desktop core (rooms, guests, reservations, payments, today, calendar, reports, users, audit) | Shipped |
| Online portal (booking, chat widget, CMS, calendar feed, housekeeping, seasonal rates, deposit claims, pending downpayment) | Shipped |
| Chatbot (NLU, slots, dialogue, lookup skill, handoff, fallback ladder) | Shipped (V7 tables not yet wired to UI/analytics) |
| Pending-downpayment flow (PENDING status, proof upload) | Shipped (V8) |
| CI | Java + portal unit/smoke; loads V1,V3,V4,V5,V6 only (missing V7,V8) |
| Tests | Java 161 unit tests green; portal 36 tests; no dialogue/slot unit tests |

## 2. P0 — Must fix before the next release

### 2.1 CI loads every released migration
- **Problem:** `.github/workflows/ci.yml` loads V1,V3,V4,V5,V6 but not V2,V7,V8.
  Integration tests and smoke tests run against an incomplete schema, so
  `conversations.locale`, `chat_knowledge`, `deposit_claims.proof`, and the
  `PENDING` reservation status are never exercised in CI.
- **Change:** add `V2__online_bookings.sql`, `V7__chat_professional.sql`,
  `V8__pending_downpayment.sql` to both migration loops; load V2 before V3.
- **Files:** `.github/workflows/ci.yml`
- **Done:** CI green on a fresh MySQL with all migrations.

### 2.2 README documents V7 and V8
- **Problem:** README §1 lists migrations up to V6 only. Operators following the
  README will miss the chat-professional and pending-downpayment migrations.
- **Change:** add install blocks for V7 (admin, once) and V8 (admin, once),
  matching the existing wording.
- **Files:** `README.md`
- **Done:** a new machine can follow README top-to-bottom and reach a working
  system.

### 2.3 Portal unit tests for chat modules
- **Problem:** `portal/src/chat/{nlu,slots,dialogue}.js` have no tests, so
  regressions in intent matching and date parsing are invisible.
- **Change:** add `portal/test/nlu.test.js`, `slots.test.js`, `dialogue.test.js`
  (fake pool) covering EN+FIL phrases, date edge cases, fallback ladder, handoff.
- **Files:** `portal/test/*`
- **Done:** `npm test` runs the new suites; all green.

### 2.4 Remove debug logging from dialogue
- **Problem:** `dialogue.js` calls `console.error('DEBUG ...')` on every message
  and lookup, leaking intent/confidence into production logs.
- **Change:** delete the two debug lines; keep a single structured log at DEBUG
  level behind an env flag if needed.
- **Files:** `portal/src/chat/dialogue.js`
- **Done:** no `DEBUG` lines in portal logs during a normal conversation.

### 2.5 V7 `chat_llm_enabled` is a dead setting
- **Problem:** the setting exists but nothing reads it. Either implement or
  remove to avoid implying capability.
- **Change (minimal):** wire a feature flag in `portal/src/lib/ai.js` that, when
  true and an `OPENAI_API_KEY`/`ANTHROPIC_API_KEY` is present, calls the LLM for
  unknown intents; otherwise keep the rule-based ladder. Default stays `false`.
- **Files:** `portal/src/lib/ai.js`, `portal/src/chat/dialogue.js`, `.env.example`
- **Done:** with the flag off, behaviour is unchanged; with it on and a key set,
  unknown questions get a grounded answer; tests cover both paths with a stub.

## 3. P1 — Next sprint

### 3.1 Chat knowledge base (editable FAQ)
- **Problem:** answers are hard-coded in `ANSWERS` and `liveAnswer`. Managers
  cannot update policy text without a deploy.
- **Change:** load active rows from `chat_knowledge` at startup and on a 5-minute
  refresh; match by keywords; fall back to hard-coded answers. Add a desktop
  "Chat knowledge" editor (Manager/Admin) writing to the table.
- **Files:** `portal/src/chat/dialogue.js`, new `portal/src/lib/knowledge.js`,
  `src/main/java/.../ui/ChatKnowledgeDialog.java` (or reuse Website tab)
- **Done:** editing an answer in the DB changes the bot reply within 5 minutes;
  audit entry written.

### 3.2 CSAT and feedback collection
- **Problem:** `chat_feedback` and `chat_csat_enabled` exist but are unused.
- **Change:** after a resolved conversation (handoff completed or 3rd-miss
  avoided), emit a `csat` payload; store score + optional comment via
  `POST /api/chat/feedback`; report average CSAT in the Reports tab.
- **Files:** `portal/src/chat/replies.js` (already has `csat`), `dialogue.js`,
  `portal/src/routes/*`, desktop Reports panel
- **Done:** score persists; report shows average and count by week.

### 3.3 Conversation routing and assignment
- **Problem:** `conversations.assigned_to`, `priority`, `handoff_reason` are
  stored but the desktop Chat tab does not filter or assign.
- **Change:** Chat tab gains filters (Waiting / Mine / All), an "Assign to me"
  action, and sorts by priority then age. Add `chat_events` logging for
  assign/resolve.
- **Files:** `src/main/java/.../ui/ChatPanel.java` (or equivalent), repo
- **Done:** a manager can claim a conversation; two staff cannot reply to the
  same one simultaneously (row lock).

### 3.4 Real-time staff replies (replace polling)
- **Problem:** staff replies are delivered by a 3-second MySQL poll
  (`startStaffReplyPump`), adding latency and DB load.
- **Change:** desktop app connects to the portal via Socket.io as a staff client
  (authenticated with a service token) and receives `staff-reply` events
  directly; keep polling as a fallback when the socket is down.
- **Files:** `portal/src/socket/chat.js`, new desktop Socket.io client,
  `src/main/java/.../service/ChatPoller.java`
- **Done:** reply latency < 1 s in the happy path; fallback verified by killing
  the socket.

### 3.5 Audit coverage for chat actions
- **Problem:** chat handoffs and resolutions are not in `audit_log`.
- **Change:** write audit entries (actor `ONLINE` or staff user) for handoff
  created, staff reply sent, conversation closed, CSAT received.
- **Files:** `portal/src/socket/chat.js`, desktop chat repo
- **Done:** audit log shows chat events with conversation id.

## 4. P2 — Later

### 4.1 Deferred v1 features still open (from `PLAN.MD` §12)
Pick these up only after the client interview confirms them:
- Official receipts / PDF confirmations and printing layouts
- Day-use and hourly bookings; function-hall bookings
- Group / block bookings and waitlists
- Guest ID capture, detailed profiles, blacklist, data-retention rules
- Importing existing records from logbooks/spreadsheets
- Custom reports beyond occupancy/revenue/cash
- Filipino-language UI (the bot already detects `fil`; desktop does not)

### 4.2 Housekeeping automation
- **Problem:** housekeeping state is manual. Checkout should mark a room
  `NEEDS_CLEANING` automatically; check-in should require `CLEAN`/`INSPECTED`.
- **Change:** on `CHECKED_OUT`, set room housekeeping to `NEEDS_CLEANING`; block
  check-in when state is not sellable (already enforced for online sales).
- **Files:** `ReservationService`, `RoomService`, `TodayPanel`
- **Done:** no manual step needed after checkout; tests cover the transition.

### 4.3 Notification outbox delivery
- **Problem:** `notifications` table queues emails but delivery/retry lives only
  in the portal; desktop-side events (check-in, payment) never notify guests.
- **Change:** a small worker (portal or desktop) drains the outbox with the
  existing 5-attempt retry; add templates for check-in confirmation and
  payment receipt.
- **Files:** `portal/src/lib/mailer.js` (or new), `notifications` repo
- **Done:** emails send when SMTP is configured; rows marked `FAILED` after 5
  attempts; manual retry button in admin UI.

### 4.4 Backup verification
- **Problem:** backups are taken but never validated; an empty/corrupt dump
  is only noticed at restore time.
- **Change:** nightly job restores the latest dump into a scratch database and
  runs `SELECT COUNT(*)` on key tables; alert (email/audit) on failure.
- **Files:** `scripts/backup-daily.sh`, new `scripts/verify-backup.*`
- **Done:** a bad dump fails the verification and is logged.

### 4.5 Performance and observability
- Add query timing to the portal (slow query log > 200 ms).
- Add a `/api/health` that reports DB ping, migration version, and uptime.
- Index audit_log and chat_messages for the new filters.
- **Done:** health endpoint green; slow queries visible in logs.

## 5. P3 — Nice-to-have

- Dark mode for the desktop (FlatLaf already supports it).
- Mobile-friendly portal PWA / offline booking draft.
- Guest self-service photo upload for damage reports.
- Multi-property support (would require schema changes; defer).
- Webhook outbox for third-party integrations (channel manager, OTA).

## 6. Cross-cutting rules

- **Migrations:** new file per change, numbered, `IF NOT EXISTS` where safe,
  documented in README. Never edit applied files.
- **Security:** no new dependency without asking; no secrets in git; service
  account keeps least privilege (admin runs migrations).
- **Testing:** every new rule gets a unit test with fakes; integration tests
  against real MySQL in CI.
- **Audit:** every mutating action writes an `audit_log` row in the same
  transaction.
- **i18n:** new user-facing strings go through a message bundle so the
  Filipino UI (P2) is possible later.

## 7. Suggested execution order (next 3 sprints)

**Sprint 1 (P0 + 3.1 start):** 2.1, 2.2, 2.3, 2.4, 2.5, start 3.1.
**Sprint 2:** finish 3.1, 3.2, 3.3, 3.5.
**Sprint 3:** 3.4, 4.2, 4.3, 4.5.

## 8. Risks

- V7/V8 applied to production without CI coverage (mitigated by 2.1).
- LLM integration (2.5) can introduce hallucinated answers; keep the
  grounded-lookup-first design and a confidence threshold.
- Real-time socket (3.4) adds operational complexity; keep polling fallback.
- Deferred features (4.1) may require large schema changes; do not start
  without client sign-off.

## 9. Success metrics

- CI green on every push with all migrations loaded.
- Portal unit test count >= 60, Java unit test count >= 180.
- Chat CSAT >= 4.0 / 5 with >= 50 responses.
- Handoff-to-reply median < 2 minutes during office hours.
- Zero unverified online deposits older than 48 hours.
- Backup verification passes 30 nights in a row.
EOF
