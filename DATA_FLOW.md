# Sergi's Beach Resort — Data Flow

Both clients (Java desktop app and Node online portal) share one MySQL database `sergis_resort`. The database is the single source of truth; each client has its own connection pool and transaction handling.

---

## 1. Clients & connections

| Client | Stack | Connection | Transaction style |
|---|---|---|---|
| Desktop app | Java 17 + Swing + Maven | JDBC via `Database` / `Jdbc*Repository` | `TransactionRunner` (thread-local; nested calls join) |
| Online portal | Node 18 + Express + Socket.io | `mysql2` pool (`portal/src/server.js`) | `pool.getConnection()` + `beginTransaction`/`commit`/`rollback` |

Repositories (Java): `JdbcAuditRepository`, `JdbcChatRepository`, `JdbcDepositClaimRepository`, `JdbcGuestRepository`, `JdbcHousekeepingRepository`, `JdbcPaymentRepository`, `JdbcRateRuleRepository`, `JdbcReservationRepository`, `JdbcRoomBlockRepository`, `JdbcRoomRepository`, `JdbcSettingsRepository`, `JdbcStaffChatRepository`, `JdbcTermsRepository`, `JdbcUserRepository`, `JdbcWebsiteRepository`. Portal accesses tables directly via SQL in routes/libs.

---

## 2. Shared configuration & audit

- `settings` (key/value) is read by both clients. The desktop Settings panel edits the money, time, cancellation, idle-lock and calendar keys; the remaining keys are seeded by the migrations and read by the portal. Keys: `front_desk_max_discount_percent`, `check_in_time`, `check_out_time`, `online_hold_hours`, `tax_percent`, `service_charge_percent`, `online_cancel_hours`, `desktop_idle_minutes`, `ical_token`, `chat_office_hours`, `chat_sla_minutes`, `chat_after_hours_message`, `chat_llm_enabled`, `chat_csat_enabled`.
- The desktop connects as the `sergis_app` MySQL account and the portal as the least-privilege `sergis_portal` account created by `sql/portal-account.sql` (SELECT/INSERT/UPDATE only on the tables it needs; no DELETE, no payments write, no users access).
- `check_in_time`/`check_out_time` are the standard times for a new booking and for availability searches that do not name times; the portal lets the guest pick any arrival and departure time, and each reservation stores its own `check_in_time` and `check_out_time`.
- `online_hold_hours` seeds `0` (automatic expiry off). The portal's `ONLINE_HOLD_HOURS` environment variable overrides the stored value when it is set; a non-positive or missing value keeps expiry off.
- `audit_log` is append-only from both sides (Java `AuditService`; portal inserts on booking, cancellation and expiry). Fields: user_id (nullable), username, action, entity, entity_id, details.
- `user_terms_acceptance` (user_id, terms_version, accepted_at) is written only by the desktop: the first-run wizard records the first Manager, and every account accepts `AppInfo.TERMS_VERSION` at sign-in. Each acceptance also writes `TERMS_ACCEPTED` to `audit_log`.

---

## 3. Room availability (shared rule)

A room is bookable on the instant interval `[check_in + check_in_time, check_out + check_out_time)` when:

1. `rooms.active = TRUE`
2. No blocking reservation whose own instants overlap. `PENDING`, `CONFIRMED` and `CHECKED_IN` all block; `CANCELLED` and `CHECKED_OUT` do not (`idx_room_dates` narrows by date, then `TIMESTAMP(check_in, check_in_time)` resolves the exact overlap).
3. No `room_blocks` row covering any night in the range
4. Guest count ≤ room capacity
5. `room_housekeeping.status` is `CLEAN` or `INSPECTED`; `DIRTY` and `OUT_OF_ORDER` rooms are not sellable. A room with no housekeeping row reads as clean.

Desktop: `ReservationService` reads `housekeeping.all()` for its availability list, nightly count and booking checks. Portal: `src/routes/rooms.js` + `src/routes/reservations.js` (transactional `SELECT ... FOR UPDATE` on the room row, then the housekeeping state) and `src/lib/housekeeping.js` for the shared rule.

---

## 4. Online booking flow (portal)

`POST /api/reservations` (`portal/src/routes/reservations.js`):

1. Rate-limit by IP; validate the body: guest name, room, check-in/check-out dates, guest count, privacy consent, lengths and email format, and optional `HH:mm` times.
2. `BEGIN`; `SELECT room ... FOR UPDATE` (row lock).
3. Availability checks: active room, housekeeping sellable, capacity, `room_blocks`, and overlap against `PENDING`/`CONFIRMED`/`CHECKED_IN` on the exact instants.
4. Guest match by email, then phone, else insert `guests` (with `consent_at`, `consent_version`). An existing guest has their details and consent refreshed.
5. Price the stay with `portal/src/lib/pricing.js`: `rate_rules` adjustments per night plus `tax_percent` and `service_charge_percent` from settings. The reservation stores `subtotal`, `total`, `service_charge` and `tax_amount`.
6. Optional downpayment claim supplied with the booking: amount must be 50%–100% of the total, with a method, a deposit reference and an optional receipt photo (image data URL, up to 1 MB). It is inserted into `deposit_claims` as `PENDING`; nothing is posted to `payments`.
7. Insert `reservations` with `status = 'PENDING'`, `booking_source = 'ONLINE'`, `created_by = NULL`, the guest's times and a `booking_reference` generated by `portal/src/lib/references.js`. A pending booking still blocks the room.
8. Insert `audit_log` (`RESERVATION_CREATED`, user_id NULL, username 'ONLINE').
9. Queue the "Booking received" email in the same transaction; it quotes the 50% amount and the reference. No row is queued when the guest gave no email.
10. `COMMIT`; return the reservation, pricing and the cancellation policy.

The public form collects a mobile number and email; the API records whichever contact fields were supplied. Guest self-service later requires the email or mobile to match the booking.

### 4.1 End-to-end reservation flow

```
Guest (booking page / site modal)
  └─ POST /api/reservations
       ├─ room row lock → availability + quote
       ├─ guests upsert (consent)
       ├─ reservations  status=PENDING  (holds the room)
       ├─ deposit_claims status=PENDING (optional, 50%–100%)
       ├─ notifications  "Booking received" (queued)
       └─ audit_log      RESERVATION_CREATED

Front desk (desktop)
  ├─ DepositClaimService.accept → payments row + claim ACCEPTED (+ audit)
  └─ ReservationService.confirm → requires paid ≥ 50% → status=CONFIRMED

Guest self-service
  ├─ lookup: reference + email/mobile → masked booking view
  ├─ cancel: PENDING before arrival, CONFIRMED before the online cutoff
  └─ deposit-claim: adds another PENDING claim for desk verification
```

---

## 5. Deposit claims (guest-declared, unverified)

- Two entry points: the optional deposit fields on `POST /api/reservations`, and `POST /api/reservations/:reference/deposit-claim`.
- The later claim requires the booking reference plus the email or mobile used to book, is rate-limited, and is accepted only while the reservation is `PENDING` or `CONFIRMED`.
- Validation is identical in both paths: amount between 50% and 100% of the total, a supported method (`GCASH`, `MAYA`, `BANK_TRANSFER`, `CARD`, `OTHER`), a reference, and an optional image data URL (PNG/JPG/WebP/GIF, up to 1 MB) stored in `deposit_claims.proof`.
- A claim is only a declaration: it stays `PENDING` and never changes the payment ledger or the reservation status by itself.
- A GCash/Maya/bank reference identifies one transfer. `depositReferenceUsed` refuses a reference that is already claimed on any booking (status other than `REJECTED`) or already posted to `payments`, so the same money can never be verified twice. The check runs on both deposit entry points.
- Desktop `DepositClaimService` lists pending claims. Accepting one writes a `payments` row (method and reference from the claim), marks the claim `ACCEPTED`, and audits `PAYMENT_RECORDED` + `DEPOSIT_CLAIM_ACCEPTED` in one transaction. Rejecting marks it `REJECTED` and audits it.
- `ReservationService.confirm` then requires at least 50% of the total in `payments` before it moves a `PENDING` booking to `CONFIRMED`; accepting a claim alone does not confirm the booking.
- The online-hold sweeper ignores bookings with a `PENDING` claim, so a guest who declared a deposit is not expired while the desk verifies it.

---

## 6. Desktop reservation flow

- `ReservationService` creates/edits/cancels with date and time validation; availability compares the stored instants, while pricing still uses the DATE columns (`bestRule` per night: room-specific rule beats all-rooms rule; among same scope, latest start date wins); enforces discount limits from settings; writes `reservations` + `payments` + `audit_log` in a transaction.
- Front-desk bookings are created as `CONFIRMED`. A `PENDING` online booking is confirmed by `ReservationService.confirm`, which checks the 50% paid threshold and audits the status change.
- Cancellation accepts `PENDING` or `CONFIRMED`; payments already taken stay on record.
- `DepositClaimService`: lists PENDING claims; accept → posts a `payments` row + marks claim ACCEPTED; reject → REJECTED. Audit logged.
- `RoomBlockService`, `HousekeepingService`, rate-rule CRUD via dialogs; all audit-logged.
- `ReportService` aggregates reservations and payments: occupancy, room revenue, service charge, tax and cash by method for a date range. Deposit claims are listed and reviewed separately by `DepositClaimService`.

---

## 7. Pricing data flow

- Desktop: `ReservationService` + `RateRuleRepository.activeForRange(roomId, from, to)`; adjustment_percent applied per night; subtotal = rate × nights; discount; total.
- Portal: `portal/src/lib/pricing.js` queries `rate_rules` and settings; same rule precedence (room rule beats all-rooms; latest start wins). Service charge and tax added as separate columns (`service_charge`, `tax_amount`) on the reservation.
- Times never change the amount: nights remain the difference between the two DATE columns.

---

## 8. Chat flow

- Guest opens the portal widget → Socket.io → `portal/src/socket/chat.js` creates/looks up `conversations` by id + access token, inserts `chat_messages` (`sender_type='guest'`, optional idempotent `client_message_id`).
- The dialogue engine (`portal/src/chat/dialogue.js`) runs before the database transaction, reads active `chat_knowledge` rows (and optionally an LLM when `chat_llm_enabled` is on), and returns intent, confidence, reply and handoff state. The message, AI reply (`sender_type='ai'`, intent/confidence/metadata) and conversation status are then written in one transaction.
- A handoff sets `WAITING_STAFF` / `needs_human=TRUE` with `last_intent`, `handoff_reason` and `priority`.
- Staff (desktop) reads conversations via `JdbcChatRepository`, replies by inserting `chat_messages` (`sender_type='staff'`) directly to MySQL; the portal's staff-reply pump polls for new staff messages and pushes them to the guest, retrying after 30s if the database is not ready at boot.
- CSAT: `POST /api/chat/feedback` validates the conversation token before inserting `chat_feedback`. `chat_events` exists for analytics but has no writer yet.
- Internal staff chat: the `staff_chat_messages` table (sender_id FK users) backs the team thread shown inside the Messages panel (Front Desk and Manager). `sql/V4__staff_chat.sql` creates it on databases that predate it, and `sql/seed_demo.sql` clears and reseeds it. There is no separate Staff chat tab.
- The socket checks for the V1 token columns and the V7 assistant columns at startup; if either migration is missing, chat stays disabled rather than serving unauthenticated reads.

---

## 9. CMS / website content flow

- Desktop `WebsitePanel` edits `site_content`, `room_site_content`, `site_gallery` (incl. image uploads to `portal/public/uploads/`).
- Portal reads via `portal/src/routes/site.js` and `portal/src/routes/rooms.js` (`SITE_FIELDS` / `SITE_JOIN`) to render public pages; room list includes `room_site_content` display fields (display_tag, beds, highlights, amenities, image_path, sort_order).

---

## 10. Calendar feed

- `portal/src/routes/calendar.js` reads `ical_token` from `settings`, then emits iCal (VCALENDAR) of reservations + room_blocks. Consumed by external calendar apps.

---

## 11. Guest self-service

- `GET /api/reservations/lookup` requires the booking reference **and** the email or mobile used to book; both are rate-limited per IP. A wrong reference and a wrong contact return the same 404, and the returned view masks the email and phone.
- `POST /api/reservations/:reference/cancel` requires the same contact proof.
  - `PENDING` may be cancelled any time before the arrival instant.
  - `CONFIRMED` may be cancelled until `check-in − online_cancel_hours` (default 24). There is no extra grace period.
  - Nothing is cancellable once the stay has started. The cancellation, audit entry and guest email are written in one transaction.
- `POST /api/reservations/:reference/deposit-claim` lets the guest attach a downpayment claim (50%–100%, with optional receipt photo) while the booking is pending or confirmed. The booking page shows the form once a booking is looked up.
- The booking page can prefill the reference from `?ref=`; the contact stays in the form and is sent with each lookup/cancel/claim. No guest session or password is created.

---

## 12. Notifications outbox

- Writers: portal booking ("Booking received", pending wording and 50% amount), online-hold expiry, and cancellation. Deposit claims themselves do not enqueue a guest email; the desk sees them in the pending-claims list.
- Worker: `portal/src/lib/notifications.js` polls `notifications` where `status='QUEUED'` and `channel='EMAIL'`, sends via SMTP (nodemailer), and updates status/attempts/sent_at/last_error.
- A failed send stays `QUEUED` until 5 attempts, then becomes `FAILED` for a human to inspect; messages persist in the database if the mail server is down or SMTP is not configured.
- The `SMS` channel exists in the enum but the current worker only sends email.

---

## 13. Housekeeping vs blocks

- `room_housekeeping`: current cleanliness state (CLEAN/DIRTY/INSPECTED/OUT_OF_ORDER) per room, updated from desktop Today/Rooms screens. Only CLEAN and INSPECTED are sellable in both clients; this gates the desktop availability list, the nightly free-room count, booking creation and the portal's availability and booking endpoints.
- `room_blocks`: date-range unavailability (maintenance) affecting availability calculations in both clients.

---

## 14. Key indexes supporting data flow

- `reservations`: `idx_room_dates(room_id, check_in, check_out)`, `idx_status_dates(status, check_in, check_out)`, `uq_reservations_reference(booking_reference)`
- `guests`: `idx_guest_email`, `idx_guest_phone`, `idx_guest_name`
- `payments`: `idx_pay_res(reservation_id)`
- `deposit_claims`: `idx_claim_status(status)`
- `room_blocks`: `idx_block_room_dates(room_id, start_date, end_date)`
- `rate_rules`: `idx_rate_rule_dates(start_date, end_date)`
- `notifications`: `idx_notifications_pending(status, created_at)`
- `chat_messages`: `idx_chat_conv(conversation_id, created_at)`, `uq_chat_client_message`
- `conversations`: `idx_conversations_status`, `idx_conversations_updated`, `idx_conversations_res`
- `audit_log`: `idx_audit_at`, `idx_audit_entity`
