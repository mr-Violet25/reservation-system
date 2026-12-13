# Sergi's Beach Resort — Entity Relationship Diagram (ERD)

Database: `sergis_resort` (MySQL 8, utf8mb4). Schema source: the migrations in `sql/`, applied in numeric order (`V1`–`V10`). `V1` is the base schema; the later files add the remaining tables and columns. Both the Java desktop app and the Node portal read/write these same tables.

A room is sellable only while its `room_housekeeping.status` is `CLEAN` or `INSPECTED`; `DIRTY` and `OUT_OF_ORDER` rooms are excluded from availability and refused at booking time in both clients.

## Legend
- **PK** = primary key, **FK** = foreign key, **AI** = auto-increment, **UQ** = unique.
- `→` = references. `ON DELETE` noted where applicable.
- Cardinality shown as `1──*` (one-to-many) or `1──1` (one-to-one).

---

## Entity: `users` (desktop accounts)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| username | VARCHAR(50) | NOT NULL, UQ |
| full_name | VARCHAR(100) | NOT NULL |
| password_hash | VARCHAR(100) | NOT NULL |
| role | ENUM('FRONT_DESK','MANAGER') | NOT NULL, DEFAULT 'FRONT_DESK' |
| active | BOOLEAN | NOT NULL, DEFAULT TRUE |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| last_login | TIMESTAMP | NULL |

---

## Entity: `user_terms_acceptance` (terms accepted per staff account)

| Column | Type | Constraints |
|---|---|---|
| user_id | INT | PK, FK → `users.id` ON DELETE CASCADE |
| terms_version | VARCHAR(20) | PK |
| accepted_at | DATETIME | NOT NULL |

One row per account and version. The console asks for `AppInfo.TERMS_VERSION` at sign-in,
records acceptance here and in `audit_log` (`TERMS_ACCEPTED`), and shows the time in the
About box and Settings → Application. Raising the version asks every account again without
a migration.

---

## Entity: `rooms` (sellable inventory)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| name | VARCHAR(50) | NOT NULL, UQ |
| type | VARCHAR(40) | NOT NULL |
| capacity | INT | NOT NULL, CHECK (>0) |
| rate_per_night | DECIMAL(10,2) | NOT NULL, CHECK (>=0) |
| active | BOOLEAN | NOT NULL, DEFAULT TRUE |

---

## Entity: `guests` (people)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| full_name | VARCHAR(100) | NOT NULL |
| phone | VARCHAR(30) | NULL |
| email | VARCHAR(100) | NULL |
| notes | VARCHAR(500) | NULL |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| consent_at | TIMESTAMP | NULL (V3 — Data Privacy Act RA 10173) |
| consent_version | VARCHAR(20) | NULL |

Indexes: `idx_guest_name(full_name)`, `idx_guest_email(email)`, `idx_guest_phone(phone)`.

---

## Entity: `reservations` (bookings)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| guest_id | INT | FK → guests.id, NOT NULL |
| room_id | INT | FK → rooms.id, NOT NULL |
| check_in | DATE | NOT NULL |
| check_out | DATE | NOT NULL, CHECK (check_out > check_in) |
| check_in_time | TIME | NOT NULL, DEFAULT '14:00:00' (V10) |
| check_out_time | TIME | NOT NULL, DEFAULT '12:00:00' (V10) |
| num_guests | INT | NOT NULL, CHECK (>0) |
| subtotal | DECIMAL(10,2) | NOT NULL (rate × nights, before discount) |
| discount_percent | DECIMAL(5,2) | NOT NULL, DEFAULT 0, CHECK (0..100) |
| total | DECIMAL(10,2) | NOT NULL (after discount, service charge and tax) |
| status | ENUM('PENDING','CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED') | NOT NULL, DEFAULT 'CONFIRMED' |
| notes | VARCHAR(500) | NULL |
| created_by | INT | FK → users.id, NULL (NULL for online portal bookings) |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| booking_source | ENUM('FRONT_DESK','ONLINE') | NOT NULL, DEFAULT 'FRONT_DESK' |
| booking_reference | VARCHAR(12) | UQ, NULL (V3 — SBR-XXXXXXXX) |
| service_charge | DECIMAL(10,2) | NOT NULL, DEFAULT 0 (V3) |
| tax_amount | DECIMAL(10,2) | NOT NULL, DEFAULT 0 (V3) |

Indexes: `idx_room_dates(room_id, check_in, check_out)`, `idx_status_dates(status, check_in, check_out)`, `uq_reservations_reference(booking_reference)`.

Online bookings are inserted as `PENDING` (V1/V8); they still hold the room and are counted by availability. The front desk confirms one only after at least 50% of the total is in the `payments` ledger. Front-desk bookings default to `CONFIRMED`.

A stay occupies the instant interval `[check_in + check_in_time, check_out + check_out_time)`. The overlap predicate compares `TIMESTAMP(check_in, check_in_time)` and `TIMESTAMP(check_out, check_out_time)`, so a 12:00 checkout and a 14:00 check-in on the same date are compatible while overlapping times are not. Pricing, occupancy and reports still count the whole nights between the two DATE columns; times never change the amount.

---

## Entity: `payments` (ledger; negative amount = refund)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| reservation_id | INT | FK → reservations.id, NOT NULL |
| amount | DECIMAL(10,2) | NOT NULL, CHECK (<>0) |
| method | ENUM('CASH','GCASH','MAYA','BANK_TRANSFER','CARD','OTHER') | NOT NULL |
| reference | VARCHAR(60) | NULL (transaction/reference number) |
| note | VARCHAR(200) | NULL |
| paid_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| received_by | INT | FK → users.id, NOT NULL |

Index: `idx_pay_res(reservation_id)`.

---

## Entity: `deposit_claims` (guest-asserted online deposits, unverified)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| reservation_id | INT | FK → reservations.id ON DELETE CASCADE, NOT NULL |
| amount | DECIMAL(10,2) | NOT NULL, CHECK (>0) |
| method | ENUM('GCASH','MAYA','BANK_TRANSFER','CARD','OTHER') | NOT NULL |
| reference | VARCHAR(60) | NOT NULL |
| proof | MEDIUMTEXT | NULL (base64 image data URL, up to 1 MB; V3/V8) |
| status | ENUM('PENDING','ACCEPTED','REJECTED') | NOT NULL, DEFAULT 'PENDING' |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| reviewed_by | INT | FK → users.id ON DELETE SET NULL |
| reviewed_at | TIMESTAMP | NULL |

Index: `idx_claim_status(status)`.

---

## Entity: `settings` (key/value config)

| Column | Type | Constraints |
|---|---|---|
| setting_key | VARCHAR(50) | PK |
| setting_value | VARCHAR(200) | NOT NULL |

Seeded keys (V1/V3/V7): `front_desk_max_discount_percent`, `check_in_time`, `check_out_time`, `online_hold_hours`, `tax_percent`, `service_charge_percent`, `online_cancel_hours`, `desktop_idle_minutes`, `ical_token`, `chat_office_hours`, `chat_sla_minutes`, `chat_after_hours_message`, `chat_llm_enabled`, `chat_csat_enabled`.

`online_hold_hours` seeds `0`, which disables automatic expiry of unpaid online bookings; the portal can override it with the `ONLINE_HOLD_HOURS` environment variable.

Consumed: desktop reads `front_desk_max_discount_percent`, `check_in_time`, `check_out_time`, `tax_percent`, `service_charge_percent`, `online_cancel_hours`, `desktop_idle_minutes`, `ical_token`; portal reads `online_hold_hours`, `check_in_time`, `check_out_time`, `tax_percent`, `service_charge_percent`, `online_cancel_hours`, `ical_token`, `chat_llm_enabled` and `chat_csat_enabled`. The two time keys are the defaults for a new booking and for availability searches that do not name times; the guest may pick other times in the portal, and each reservation stores the times it was actually sold with.

---

## Entity: `audit_log` (append-only trail)

| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK, AI |
| at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| user_id | INT | FK → users.id (nullable; NULL for failed logins / portal actions) |
| username | VARCHAR(50) | NULL |
| action | VARCHAR(40) | NOT NULL (e.g. RESERVATION_CREATED, PAYMENT_RECORDED, LOGIN_FAILED) |
| entity | VARCHAR(30) | NULL (e.g. RESERVATION) |
| entity_id | INT | NULL |
| details | VARCHAR(500) | NULL |

Indexes: `idx_audit_at(at)`, `idx_audit_entity(entity, entity_id)`.

---

## Entity: `site_content` (CMS page copy)

| Column | Type | Constraints |
|---|---|---|
| content_key | VARCHAR(60) | PK |
| content_value | TEXT | NOT NULL |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |

---

## Entity: `room_site_content` (per-room website listing)

| Column | Type | Constraints |
|---|---|---|
| room_id | INT | PK, FK → rooms.id ON DELETE CASCADE |
| display_tag | VARCHAR(40) | NULL |
| beds | VARCHAR(180) | NULL |
| highlights | VARCHAR(500) | NULL |
| amenities | VARCHAR(400) | NULL |
| image_path | VARCHAR(255) | NULL |
| sort_order | INT | NOT NULL, DEFAULT 0 |

---

## Entity: `site_gallery` (website photos)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| title | VARCHAR(80) | NOT NULL |
| caption | VARCHAR(200) | NULL |
| category | ENUM('beachfront','accommodations','cottages','dining','events','facilities','activities') | NOT NULL, DEFAULT 'beachfront' |
| image_path | VARCHAR(255) | NULL |
| sort_order | INT | NOT NULL, DEFAULT 0 |
| active | BOOLEAN | NOT NULL, DEFAULT TRUE |

---

## Entity: `conversations` (guest↔staff threads)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| guest_name | VARCHAR(100) | NOT NULL |
| guest_email | VARCHAR(100) | NULL |
| guest_phone | VARCHAR(30) | NULL |
| status | ENUM('OPEN','WAITING_STAFF','RESOLVED','CLOSED') | NOT NULL, DEFAULT 'OPEN' |
| needs_human | BOOLEAN | NOT NULL, DEFAULT FALSE |
| reservation_id | INT | FK → reservations.id ON DELETE SET NULL |
| access_token | CHAR(48) | NULL (guest session token) |
| locale | VARCHAR(10) | NOT NULL, DEFAULT 'en' (V7) |
| channel | VARCHAR(20) | NOT NULL, DEFAULT 'web' (V7) |
| assigned_to | INT | FK → users.id, NULL (V7) |
| handoff_reason | VARCHAR(200) | NULL (V7) |
| priority | TINYINT | NOT NULL, DEFAULT 0 (V7) |
| last_intent | VARCHAR(60) | NULL (V7) |
| csat | TINYINT | NULL (V7) |
| closed_at | TIMESTAMP | NULL (V7) |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |

Indexes: `idx_conversations_status(status)`, `idx_conversations_updated(updated_at)`, `idx_conversations_res(reservation_id)`.

---

## Entity: `chat_messages`

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| conversation_id | INT | FK → conversations.id ON DELETE CASCADE, NOT NULL |
| sender_type | ENUM('guest','staff','ai') | NOT NULL |
| sender_name | VARCHAR(100) | NOT NULL |
| message | TEXT | NOT NULL |
| client_message_id | VARCHAR(64) | NULL |
| ai_handled | BOOLEAN | NOT NULL, DEFAULT FALSE |
| intent | VARCHAR(60) | NULL (V7) |
| confidence | DECIMAL(4,3) | NULL (V7) |
| source_refs | JSON | NULL (V7) |
| metadata | JSON | NULL (V7) |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

Unique: `uq_chat_client_message(conversation_id, client_message_id)`. Index: `idx_chat_conv(conversation_id, created_at)`.

---

## Entity: `chat_knowledge` (editable FAQ / policy answers)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| slug | VARCHAR(80) | NOT NULL, UQ |
| category | VARCHAR(40) | NOT NULL |
| question | VARCHAR(200) | NOT NULL |
| answer | TEXT | NOT NULL |
| keywords | VARCHAR(400) | NOT NULL |
| active | BOOLEAN | NOT NULL, DEFAULT TRUE |
| updated_by | INT | NULL (no FK in V7) |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |

Read by the portal dialogue engine (`chat/dialogue.js`) when answering guest questions.

---

## Entity: `chat_feedback` (guest CSAT ratings)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| conversation_id | INT | FK → conversations.id ON DELETE CASCADE, NOT NULL |
| score | TINYINT | NOT NULL (1–5) |
| comment | VARCHAR(500) | NULL |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

Written by `POST /api/chat/feedback`, which requires the conversation's access token.

---

## Entity: `chat_events` (chat analytics log)

| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK, AI |
| conversation_id | INT | NULL (no FK) |
| event | VARCHAR(40) | NOT NULL |
| detail | JSON | NULL |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

Index: `idx_chat_events_event(event, created_at)`. Created by V7 for analytics; the current code does not write to it yet.

---

## Entity: `staff_chat_messages` (legacy internal chat)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| sender_id | INT | FK → users.id ON DELETE SET NULL |
| sender_name | VARCHAR(100) | NOT NULL |
| sender_role | VARCHAR(20) | NOT NULL |
| message | TEXT | NOT NULL |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

Index: `idx_staff_chat_created(created_at)`.

---

## Entity: `notifications` (outbox for guest notices)

| Column | Type | Constraints |
|---|---|---|
| id | BIGINT | PK, AI |
| channel | ENUM('EMAIL','SMS') | NOT NULL, DEFAULT 'EMAIL' |
| recipient | VARCHAR(190) | NOT NULL |
| subject | VARCHAR(190) | NOT NULL |
| body | TEXT | NOT NULL |
| related_type | VARCHAR(20) | NULL (e.g. RESERVATION) |
| related_id | INT | NULL |
| status | ENUM('QUEUED','SENT','FAILED','SKIPPED') | NOT NULL, DEFAULT 'QUEUED' |
| attempts | INT | NOT NULL, DEFAULT 0 |
| last_error | VARCHAR(300) | NULL |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |
| sent_at | TIMESTAMP | NULL |

Index: `idx_notifications_pending(status, created_at)`.

---

## Entity: `room_blocks` (maintenance closures)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| room_id | INT | FK → rooms.id ON DELETE CASCADE, NOT NULL |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL, CHECK (end_date > start_date) |
| reason | VARCHAR(120) | NOT NULL |
| created_by | INT | FK → users.id ON DELETE SET NULL |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

Index: `idx_block_room_dates(room_id, start_date, end_date)`.

---

## Entity: `room_housekeeping` (per-room cleaning state)

| Column | Type | Constraints |
|---|---|---|
| room_id | INT | PK, FK → rooms.id ON DELETE CASCADE |
| status | ENUM('CLEAN','DIRTY','INSPECTED','OUT_OF_ORDER') | NOT NULL, DEFAULT 'CLEAN' |
| updated_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP |
| updated_by | INT | FK → users.id ON DELETE SET NULL |

---

## Entity: `rate_rules` (seasonal / weekend pricing)

| Column | Type | Constraints |
|---|---|---|
| id | INT | PK, AI |
| name | VARCHAR(60) | NOT NULL |
| room_id | INT | FK → rooms.id ON DELETE CASCADE, NULL (= every room) |
| start_date | DATE | NOT NULL |
| end_date | DATE | NOT NULL, CHECK (end_date > start_date) |
| adjustment_percent | DECIMAL(6,2) | NOT NULL (+15 peak, -10 promo) |
| active | BOOLEAN | NOT NULL, DEFAULT TRUE |
| created_at | TIMESTAMP | NOT NULL, DEFAULT CURRENT_TIMESTAMP |

Index: `idx_rate_rule_dates(start_date, end_date)`.

---

## Relationship summary (cardinality)

```
users 1──* reservations            (created_by, nullable)
users 1──* payments                (received_by)
users 1──* audit_log               (user_id, nullable)
users 1──* staff_chat_messages     (sender_id, nullable)
users 1──* room_blocks             (created_by, nullable)
users 1──* room_housekeeping       (updated_by, nullable)
users 1──* deposit_claims          (reviewed_by, nullable)
users 1──* conversations           (assigned_to, nullable)

rooms 1──* reservations            (room_id)
rooms 1──* room_blocks             (room_id)
rooms 1──1 room_housekeeping       (room_id)
rooms 1──1 room_site_content       (room_id)
rooms 1──* rate_rules             (room_id, nullable = all rooms)

guests 1──* reservations           (guest_id)

reservations 1──* payments         (reservation_id)
reservations 1──* deposit_claims   (reservation_id)
reservations 1──* conversations    (reservation_id, nullable, ON DELETE SET NULL)
reservations 1──* notifications    (related_type='RESERVATION', related_id)

conversations 1──* chat_messages    (conversation_id, ON DELETE CASCADE)
conversations 1──* chat_feedback    (conversation_id, ON DELETE CASCADE)
```
