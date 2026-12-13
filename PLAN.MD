# Sergi's Beach Resort and Hotel — Reservation System: Project Plan (v1)
 
Instructions for the implementing agent. Read this whole file before writing code. Build in the phases in §9, in order, and stop to confirm at the end of each phase.
 
**Version 1 goal:** a complete, working, professionally built desktop system for front-desk operations. Features that depend on the client interview are listed in §12 and must **not** be built yet. Design so they can be added later without rewrites.
 
## 1. Scope of v1
 
**In scope**
- Staff login with three roles (Front Desk, Manager, Admin) and enforced permissions
- Rooms: view (all roles), add/edit/deactivate (Manager, Admin)
- Guests: add, edit, search
- Reservations: create, edit, cancel, check in, check out, search, with safe double-booking prevention
- Flat nightly pricing with a manual discount percentage (limit depends on role)
- Payments: record deposits and payments, refunds, running balance, payment status
- Today screen: arrivals, departures, in-house guests, rooms available
- Room calendar (rooms × dates grid) showing who is where
- Reports: occupancy and revenue for a date range; CSV export of reservations
- User management and audit log viewer (Admin)
- Audit trail of every important change
**Out of scope for v1 desktop core** — see §12.

**In scope for online reservation portal (v1.5):**
- Public web booking page: guest picks room, dates, and guest count; creates a reservation with source `ONLINE` in the shared MySQL database
- Real-time chat widget: AI replies first; escalates to a human manager when the AI can't answer
- Online reservations and chat messages surface in the desktop Swing app (polling a local endpoint / Socket.io)
 
## 2. Fixed technical decisions (do not change without asking)
 
| Concern | Decision |
|---|---|
| Language / JDK | Java 17+ (records, text blocks, switch expressions OK) |
| UI toolkit | **Swing** (AWT only for layouts/events). No JavaFX. |
| Database | **MySQL 8** via JDBC (`com.mysql:mysql-connector-j`) |
| Data access | Plain JDBC with `PreparedStatement`. No ORM. |
| Connection handling | HikariCP pool (`com.zaxxer:HikariCP`) behind the `Database` class |
| Password hashing | BCrypt (`at.favre.lib:bcrypt`), cost 12 |
| Logging | `java.util.logging` to a rotating file in `logs/` plus console. Never log passwords or full guest data. |
| Build | Maven. Run with `mvn exec:java`. Package a runnable JAR (shade or assembly plugin). |
| Tests | JUnit 5 |
| Dates | `java.time` only (`LocalDate`, `LocalDateTime`, `Clock`). `java.util.Date` only to feed `JSpinner`. |
| Money | `BigDecimal`, stored as `DECIMAL(10,2)`, rounded `HALF_UP` to 2 places, displayed as Philippine peso (`₱1,234.50`) |
| Look and feel | FlatLaf (`com.formdev:flatlaf`) for a modern, consistent look; falls back to system L&F if it fails to load |
| Date input | Swing has no date picker: use `LGoodDatePicker` (`com.github.lgooddatepicker:LGoodDatePicker`) |
| Online portal | Node.js / Express + Socket.io; shares the same `sergis_resort` MySQL database |
| Chat / real-time | Socket.io; messages stored in MySQL; AI replies first, human escalation on failure |
| Cloud services | None — everything runs on localhost; no Firebase or third-party messaging services |

Do not add other dependencies without asking.
 
## 3. Architecture
 
Strict layering. Dependencies point one way: `ui → service → (interfaces) ← repo`, and everyone uses `model`.
 
```
com.sergis.resort
├── Main                        // L&F, first-run setup check, shows LoginDialog then MainFrame (on the EDT)
├── model                       // immutable records/enums; no logic beyond tiny helpers
│   ├── Room, Guest, Reservation, Payment, User, AuditEntry (records)
│   ├── ReservationStatus       // CONFIRMED, CHECKED_IN, CHECKED_OUT, CANCELLED; blocksRoom()
│   ├── PaymentMethod           // CASH, GCASH, MAYA, BANK_TRANSFER, CARD, OTHER
│   ├── PaymentStatus           // UNPAID, PARTIAL, PAID (derived, never stored)
│   ├── Role                    // FRONT_DESK, MANAGER -> Set<Permission>
│   ├── Permission              // see §4
│   └── DateRange               // overlaps(), nights()
├── security
│   ├── PasswordHasher          // BCrypt wrapper
│   ├── Session                 // holds the logged-in User; passed explicitly, not a hidden global
│   └── Authz                   // require(User actor, Permission p) -> throws AccessDeniedException
├── service                     // ALL business rules; no Swing, no JDBC
│   ├── AuthService             // login, lockout, first-run admin creation, change password
│   ├── ReservationService, PaymentService, RoomService, GuestService
│   ├── ReportService, UserService, AuditService
│   ├── *Repository interfaces  // implemented by the repo layer
│   └── BookingException, AccessDeniedException   // checked, user-facing messages
├── repo                        // JDBC only; no business rules
│   ├── Database                // HikariCP DataSource from db.properties
│   ├── Jdbc*Repository classes
│   └── DataAccessException     // unchecked wrapper for SQLException
└── ui                          // Swing only; never writes SQL, never decides permissions alone
    ├── LoginDialog, FirstRunSetupDialog
    ├── MainFrame               // tabs shown depend on the user's permissions
    ├── TodayPanel, ReservationsPanel, CalendarPanel, GuestsPanel, RoomsPanel
    ├── ReportsPanel, UsersPanel, AuditLogPanel
    ├── dialogs: ReservationDialog (new/edit), PaymentDialog, GuestDialog, RoomDialog, UserDialog
    └── Async (SwingWorker helper), Ui (money format, error dialogs), table models
```
 
Rules for the layers:
- Business rules (dates, capacity, pricing, discounts, status transitions, permissions) live **only** in the service layer.
- Every service method that changes data takes the acting `User` as its first parameter and calls `Authz.require(...)` first. Hiding a button in the UI is a convenience, never the security.
- Services depend on repository **interfaces**, so they are unit-tested with in-memory fakes. No MySQL needed for unit tests.
- Every service method that changes data writes an audit entry **in the same transaction** as the change.
- `BookingException` / `AccessDeniedException` = user-correctable, show the message in a warning dialog. `DataAccessException` = infrastructure failure: log the stack trace, show a generic error.
## 4. Roles and permissions
 
Three roles. Role is a single enum column on the user. No per-user custom permissions.
 
| Permission | Front Desk | Manager | Admin |
|---|:-:|:-:|:-:|
| VIEW_ROOMS, VIEW_GUESTS, VIEW_RESERVATIONS, VIEW_TODAY, VIEW_CALENDAR | ✓ | ✓ | ✓ |
| MANAGE_GUESTS (add/edit) | ✓ | ✓ | ✓ |
| CREATE_RESERVATION, EDIT_RESERVATION | ✓ | ✓ | ✓ |
| CANCEL_RESERVATION | ✓ | ✓ | ✓ |
| CHECK_IN_OUT | ✓ | ✓ | ✓ |
| RECORD_PAYMENT | ✓ | ✓ | ✓ |
| DISCOUNT_LIMITED (up to the front-desk limit in settings, default 10%) | ✓ | ✓ | ✓ |
| DISCOUNT_ANY (any percentage 0–100) |  | ✓ | ✓ |
| REFUND_PAYMENT |  | ✓ | ✓ |
| MANAGE_ROOMS (add/edit/deactivate, change rates) |  | ✓ | ✓ |
| VIEW_REPORTS, EXPORT_DATA |  | ✓ | ✓ |
| MANAGE_USERS |  |  | ✓ |
| VIEW_AUDIT_LOG |  |  | ✓ |
| MANAGE_SETTINGS |  |  | ✓ |
 
Security rules:
- **No default password anywhere.** On first run, when the `users` table is empty, the app shows `FirstRunSetupDialog` to create the first Admin (username, full name, password entered twice).
- Passwords: minimum 8 characters, hashed with BCrypt cost 12. Never stored, logged, or shown in plain text.
- Login lockout: after 5 consecutive failed attempts for a username, block that username for 5 minutes (in-memory is enough). Show a generic "invalid username or password" message that does not reveal which part was wrong.
- Admin cannot deactivate or demote themselves, and the last active Admin can never be deactivated or demoted.
- Deactivate users instead of deleting them, so audit history stays intact.
- A user can change their own password (must enter the current one).
- The logged-in user is shown in the main window (name and role) with a Log out button.
## 5. Database
 
Database name: `sergis_resort`. The whole schema lives in a single file `sql/V1__schema.sql` (one file per deployment), safe to run once. Do not edit an applied schema; add changes to a new migration only if the single-file setup is split again.
 
```sql
CREATE DATABASE IF NOT EXISTS sergis_resort CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE sergis_resort;
 
CREATE TABLE users (
  id INT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  full_name VARCHAR(100) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role ENUM('FRONT_DESK','MANAGER') NOT NULL DEFAULT 'FRONT_DESK',
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_login TIMESTAMP NULL
);
 
CREATE TABLE rooms (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(50) NOT NULL UNIQUE,
  type VARCHAR(40) NOT NULL,
  capacity INT NOT NULL CHECK (capacity > 0),
  rate_per_night DECIMAL(10,2) NOT NULL CHECK (rate_per_night >= 0),
  active BOOLEAN NOT NULL DEFAULT TRUE
);
 
CREATE TABLE guests (
  id INT AUTO_INCREMENT PRIMARY KEY,
  full_name VARCHAR(100) NOT NULL,
  phone VARCHAR(30),
  email VARCHAR(100),
  notes VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_guest_name (full_name)
);
 
CREATE TABLE reservations (
  id INT AUTO_INCREMENT PRIMARY KEY,
  guest_id INT NOT NULL,
  room_id INT NOT NULL,
  check_in DATE NOT NULL,
  check_out DATE NOT NULL,
  num_guests INT NOT NULL CHECK (num_guests > 0),
  subtotal DECIMAL(10,2) NOT NULL,              -- rate_at_booking * nights
  discount_percent DECIMAL(5,2) NOT NULL DEFAULT 0 CHECK (discount_percent BETWEEN 0 AND 100),
  total DECIMAL(10,2) NOT NULL,                 -- subtotal after discount
  status ENUM('CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
  notes VARCHAR(500),
  created_by INT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_res_guest FOREIGN KEY (guest_id) REFERENCES guests(id),
  CONSTRAINT fk_res_room  FOREIGN KEY (room_id)  REFERENCES rooms(id),
  CONSTRAINT fk_res_user  FOREIGN KEY (created_by) REFERENCES users(id),
  CONSTRAINT chk_dates CHECK (check_out > check_in),
  INDEX idx_room_dates (room_id, check_in, check_out),
  INDEX idx_status_dates (status, check_in, check_out)
);
 
CREATE TABLE payments (
  id INT AUTO_INCREMENT PRIMARY KEY,
  reservation_id INT NOT NULL,
  amount DECIMAL(10,2) NOT NULL CHECK (amount <> 0),   -- negative = refund
  method ENUM('CASH','GCASH','MAYA','BANK_TRANSFER','CARD','OTHER') NOT NULL,
  reference VARCHAR(60),                               -- e.g. transaction/reference number
  note VARCHAR(200),
  paid_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  received_by INT NOT NULL,
  CONSTRAINT fk_pay_res  FOREIGN KEY (reservation_id) REFERENCES reservations(id),
  CONSTRAINT fk_pay_user FOREIGN KEY (received_by) REFERENCES users(id),
  INDEX idx_pay_res (reservation_id)
);
 
CREATE TABLE settings (
  setting_key VARCHAR(50) PRIMARY KEY,
  setting_value VARCHAR(200) NOT NULL
);
INSERT INTO settings VALUES
  ('front_desk_max_discount_percent','10'),
  ('check_in_time','14:00'),
  ('check_out_time','12:00');
 
CREATE TABLE audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  user_id INT NULL,                  -- NULL only for failed logins by unknown usernames
  username VARCHAR(50),
  action VARCHAR(40) NOT NULL,       -- e.g. RESERVATION_CREATED, PAYMENT_RECORDED, LOGIN_FAILED
  entity VARCHAR(30),                -- e.g. RESERVATION
  entity_id INT,
  details VARCHAR(500),
  INDEX idx_audit_at (at),
  INDEX idx_audit_entity (entity, entity_id)
);
 
INSERT INTO rooms (name, type, capacity, rate_per_night) VALUES
  ('Room 101','Standard Room',2,2500.00), ('Room 102','Standard Room',2,2500.00),
  ('Room 201','Family Room',5,4500.00),
  ('Cottage A','Beachfront Cottage',4,6000.00), ('Cottage B','Beachfront Cottage',4,6000.00),
  ('Villa Sergi','Villa',8,12000.00);
```
 
Notes:
- Sample rooms are placeholder data; the client will provide the real list.
- A reservation stores the **price at booking time** (`subtotal`), so later rate changes never alter existing bookings.
- Connection settings go in `src/main/resources/db.properties`. Add `db.properties` to `.gitignore` and commit `db.properties.example` instead. Never commit real credentials.
- The application's MySQL user should have only the rights it needs on `sergis_resort` (not `root`). Document this in the README.
## 6. Business rules (implement in the service layer, cover with tests)
 
**Stays and availability**
1. A stay is the half-open instant interval `[check_in + check_in_time, check_out + check_out_time)`. A guest leaving at 12:00 does **not** block another arriving at 14:00 on the same date (same-day turnover allowed); overlapping times still conflict. Pricing and the number of nights stay date-based.
2. Two stays overlap iff `aIn < bOut && bIn < aOut`. Only `CONFIRMED` and `CHECKED_IN` reservations block a room.
3. Dates and times: all four required; check-out strictly after check-in by date (at least one night) and instant; new check-in not before today (inject a `Clock`).
4. Capacity: `1 ≤ num_guests ≤ room.capacity`. Inactive rooms cannot be booked.
**Pricing**
5. `subtotal = room rate × nights` (rate read from the room at booking time).
6. `total = subtotal × (1 − discount_percent/100)`, `HALF_UP` to 2 decimals. The service computes it; never trust a value from the UI.
7. Discount limits: Front Desk may apply up to `front_desk_max_discount_percent` from settings; Manager and Admin may apply 0–100. Above the actor's limit → `AccessDeniedException` with a message saying a Manager must apply it. Every discount > 0 is audited.
 
**Status transitions** (anything else is rejected with a clear message)
- `CONFIRMED → CHECKED_IN` (only on or after the scheduled check-in instant; Manager/Admin may override with a reason that is audited)
- `CHECKED_IN → CHECKED_OUT`
- `CONFIRMED → CANCELLED`
- `CHECKED_IN` reservations cannot be cancelled. They must be checked out (early check-out is allowed).
**Editing a reservation**
8. Only `CONFIRMED` reservations can be edited (dates, room, guest count, discount, notes). The availability check **excludes the reservation itself**. A change that lowers the total below the amount already paid is allowed but flagged to the user (an overpaid balance needs a refund).
9. Check-in/out dates of a `CHECKED_IN` reservation can only be shortened (early departure), by Manager/Admin.
 
**Payments**
10. A payment amount must be non-zero. Positive = payment, negative = refund (refund requires `REFUND_PAYMENT`, and the refund cannot exceed the total paid so far).
11. `balance = total − sum(payments)`. `PaymentStatus`: `UNPAID` (paid = 0), `PARTIAL` (0 < paid < total), `PAID` (paid ≥ total). Derived at read time, never stored.
12. Payments are never edited or deleted. A mistake is corrected with an opposite-sign entry plus a note (audit-friendly).
13. Cancelling a reservation that has payments is allowed, but the UI must show the amount paid and tell the user to process a refund if applicable.
 
**Concurrency and integrity**
14. Creating or editing a reservation is atomic: one transaction that locks the room row (`SELECT ... FROM rooms WHERE id=? FOR UPDATE`), re-checks overlap in SQL, writes the change and the audit entry, then commits. On conflict: roll back and throw `BookingException("<room> is already booked for some of those dates.")`.
15. Status updates use `UPDATE ... WHERE id=? AND status=<expected>`; if 0 rows change, tell the user it was changed by someone else and to refresh.
 
**Rooms**
16. A room with future `CONFIRMED`/`CHECKED_IN` reservations cannot be deactivated. Rate changes affect only new bookings. Room names are unique.
 
## 7. UI spec
 
**Startup:** if `users` is empty → `FirstRunSetupDialog`. Then `LoginDialog`. Then `MainFrame`. Tabs the user lacks permission for are not shown. Window title "Sergi's Beach Resort and Hotel". Header shows the logged-in user (name, role) and Change password / Log out.
 
**Today tab (default)** — four lists/cards: Arrivals today (CONFIRMED), Departures today (CHECKED_IN, check-out today), In-house guests, and count of rooms available tonight. Buttons on each row: Check in / Check out / Add payment.
 
**Reservations tab** — toolbar: New, Edit, Check in, Check out, Cancel (with confirmation), Add payment, search (guest name, room, reservation #), status filter, date-range filter, Refresh. Sortable table: `#, Guest, Room, Check-in, Check-out, Nights, Guests, Total, Paid, Balance, Payment status, Status`. A details area for the selected reservation shows payment history.
 
**Reservation dialog (new/edit)** — guest picker with search and `New guest…`; check-in/check-out date pickers with 15-minute time pickers (date defaults today/tomorrow; time defaults from Settings; moving check-in past check-out auto-fixes check-out); guest count; **room dropdown listing only rooms available for those dates**, reloaded on date change; discount % field (disabled/limited per role, message explains the limit); live summary: nights, subtotal, discount, total; optional notes; optional initial deposit (amount, method, reference) recorded as a payment in the same transaction. `Save` disabled until valid. On a conflict error show the message and reload the room list.
 
**Payment dialog** — amount, method, reference, note; shows current total, paid, balance. Refund option visible only with permission.
 
**Calendar tab** — grid of rooms (rows) × next 14 days (columns, with prev/next buttons and a date jump). Cells are coloured by status (confirmed, checked in) and show the guest name; clicking a booked cell selects/opens that reservation, clicking an empty cell offers New reservation for that room and date. Implement with a custom `JTable` renderer; keep it read-mostly.
 
**Rooms tab** — table of rooms; Add/Edit/Deactivate for Manager/Admin (RoomDialog with validation).
 
**Guests tab** — searchable table; Add/Edit; show the guest's reservation history on selection.
 
**Reports tab (Manager/Admin)** — date-range picker; shows occupancy % (occupied room-nights ÷ available room-nights), revenue by room type, number of reservations by status, and cancellations. `Export CSV` of the reservations in the range.
 
**Users tab (Admin)** — list, add, edit role, reset password, activate/deactivate (rules in §4).
 
**Audit log tab (Admin)** — read-only table with filters for date range, user, action; newest first; paged (don't load the whole table).
 
**Swing rules**
- All Swing work on the EDT (`SwingUtilities.invokeLater` in `Main`).
- All database calls off the EDT via `Async.run(Callable, Consumer onDone, Consumer onError)` built on `SwingWorker`; show a busy cursor or disabled buttons while working.
- Ignore stale async results (e.g., a late room-availability response after the dates changed again).
- Error handling: `BookingException`/`AccessDeniedException` → warning dialog with the message; anything else → log the stack trace and show a generic error dialog.
- Validate every input field (required, length, number format, date order) before calling the service and show inline messages. The service validates again.
- Table columns sized sensibly, money right-aligned, dates in `yyyy-MM-dd` (or `MMM d, yyyy` display), consistent fonts and spacing.
## 8. Audit trail
 
Write an `audit_log` row for: login success, login failure, logout, password change; user created/edited/deactivated; room created/edited/deactivated/rate changed; guest created/edited; reservation created/edited/cancelled/checked in/checked out (including overrides and discounts with the reason); payment recorded/refunded; settings changed.
 
`details` is a short human-readable string (e.g. `Room 101, 2026-12-24 to 2026-12-27, discount 10%`). Never put passwords or hashes in it.
 
## 9. Implementation phases
 
**Phase 1 — Foundation**
- Maven project and `pom.xml` with the dependencies in §2.
- `sql/V1__schema.sql`, `db.properties.example`, `.gitignore`, `Database` (HikariCP), logging setup.
- Model records/enums, `Role`, `Permission`, `DateRange`.
- Done when: `mvn compile` passes and the schema loads cleanly in MySQL.
**Phase 2 — Security**
- `PasswordHasher`, `Authz`, `Session`, `AuthService` (login, lockout, first-run admin, change password), `UserService`, `AuditService`, JDBC repositories for users and audit.
- Unit tests for permission matrix, lockout, password rules, last-Admin protection.
- Done when: `mvn test` passes.
**Phase 3 — Reservation, payment and room rules (no UI)**
- Repository interfaces, JDBC implementations with the locking from rule 14, services for reservations, payments, rooms, guests, reports.
- Unit tests with in-memory fakes covering every rule in §6.
- Done when: `mvn test` passes and a small integration test (or documented manual script) proves a double-booking attempt fails against real MySQL.
**Phase 4 — Core screens**
- `Main`, `Async`, `Ui`, FlatLaf, `FirstRunSetupDialog`, `LoginDialog`, `MainFrame` with permission-based tabs.
- Reservations tab, ReservationDialog, GuestDialog, Guests tab, Rooms tab (+ RoomDialog).
- Done when: a Front Desk user can log in, create/edit/check in/check out/cancel a booking end to end against real MySQL, and a double-booking attempt is rejected.
**Phase 5 — Payments and Today**
- PaymentDialog, balance and status columns, payment history, Today tab.
- Done when: deposits, partial payments, refunds (Manager), and balances behave per §6.
**Phase 6 — Calendar, reports, admin**
- Calendar tab, Reports tab + CSV export, Users tab, Audit log tab, change password.
- Done when: each role sees exactly the tabs and actions in §4.
**Phase 7 — Hardening and delivery**
- Review error paths, long-running queries, empty states, keyboard shortcuts (Enter to confirm, Esc to close dialogs), tab order.
- Runnable JAR build, `README.md` (setup, MySQL user and rights, first run, backup), `scripts/backup.sh` or `.bat` using `mysqldump`, manual test checklist (§10), sample seed data script for demos (clearly separate from production schema).
- Done when: a clean machine can follow the README and run the system.
## 10. Testing
 
**Unit tests** (fake repositories, fixed `Clock`) — minimum cases:
- Pricing: total = rate × nights; discount rounding; discount limit per role
- Dates and times: check-out on/before check-in rejected; at least one night; past check-in rejected; overlapping instants rejected while a same-day 12:00/14:00 turnover is allowed
- Capacity exceeded rejected; inactive room rejected
- Overlap rejected; back-to-back with a time gap (12:00 checkout, 14:00 arrival) allowed; late checkout blocks an earlier arrival; cancelled and checked-out stays don't block
- Edit reservation excludes itself from the overlap check
- Status transitions: every valid and invalid pair; check-in before the scheduled date and time requires override
- Payments: zero rejected; refund needs permission and cannot exceed paid; balance and status derivation
- Permissions: every role × every permission against §4; service methods reject unauthorized actors
- Auth: wrong password, lockout after 5 failures and unlock after 5 minutes, password minimum length, first-run only when no users exist, cannot remove last Admin
- Audit: every mutating service call writes an entry
**Manual checklist** (against real MySQL, two app instances running):
- Book the same room and dates from both instances: exactly one succeeds
- Full lifecycle: book → deposit → check in → payment → check out; then cancel path with refund
- Log in as each role and confirm tabs and actions
- Kill MySQL mid-use: the app shows a clear error and recovers when MySQL returns
- Export CSV opens correctly in Excel
## 11. Quality standards (professional level)
 
- One top-level class per file; package root `com.sergis.resort`.
- Always `PreparedStatement` with bound parameters; never concatenate user input into SQL.
- Always close JDBC resources with try-with-resources; transactions have explicit commit/rollback.
- No secrets in the repository; no default credentials.
- Comments explain *why* (e.g., why the room row is locked), not *what*. Public service methods have short Javadoc stating rules and thrown exceptions.
- No business logic in `ui` and no Swing imports in `service`, `repo`, `security`, or `model`.
- No `printStackTrace()`; use the logger.
- Keep methods short and names descriptive; no unused code or commented-out blocks.
- Every phase ends with `mvn test` green and the app starting without errors.
## 12. Deferred until after the client interview (do NOT build in v1)
 
Design so these can be added later, but do not implement them now:
- Seasonal, weekend, or holiday rates; extra-person and child charges; tax and service-charge breakdown
- Official receipts or invoices, PDF confirmations and receipts, printing layouts
- Day-use, hourly, or function-hall bookings; other bookable items (boats, activities, meals)
- Group or block bookings; waitlists; overbooking
- Housekeeping status tracking
- Guest ID capture, detailed guest profiles, blacklist, data-retention rules
- Importing existing records from logbooks or spreadsheets
- Custom reports beyond §7, multi-property support, Filipino-language UI
- Automated backups and cloud or remote database hosting
## 13. Open questions (answers come from the client questionnaire)
 
- Real room list, capacities and rates; day-use or hourly needs
- Real front-desk discount limit; mandatory or promotional discounts to support
- Check-in and check-out times and same-day-turnover policy (v1 assumes it is allowed)
- Cancellation and refund policy; deposit requirements
- Number of staff, roles, and computers; network and where MySQL will live
- Required printed documents and reports

## 14. Online Reservation Portal (v1.5)

### Scope
- Public web booking page: guest selects room, check-in/check-out dates, and guest count; creates a reservation with source `ONLINE` in the shared `sergis_resort` MySQL database
- Real-time chat widget: AI replies first; escalates to a human manager when the AI cannot answer
- Online reservations and chat messages surface in the desktop Swing app

### Architecture
- **Shared database:** The portal and the desktop app both read/write the same MySQL `sergis_resort` database. No sync, no Firebase, no cloud services — everything runs on localhost.
- **Portal:** Node.js / Express HTTP API serving a small web frontend (HTML/JS). Writes reservations and guests into MySQL using the same domain rules as the desktop service layer.
- **Chat:** Socket.io for real-time messaging between guest and staff. Messages stored in a `chat_messages` MySQL table. AI provides the first reply; messages flagged `needs_human` are routed to a manager.
- **Desktop integration:** The Swing app polls a local endpoint (or connects as a Socket.io client) every 30–60 seconds for new online reservations and new chat messages, then refreshes its tables in place.

### Data additions (new migration `V2__...`)
- `reservations.booking_source ENUM('FRONT_DESK','ONLINE')` — defaults to `FRONT_DESK`
- `chat_messages(id, conversation_id, sender_type, sender_name, message, ai_handled, needs_human, created_at)`
- `conversations(id, guest_name, guest_email, status, created_at, updated_at)`

### Phases
1. **Foundation:** single schema file `sql/V1__schema.sql` additions; Node/Express project skeleton; shared DB config
2. **Booking portal:** Public booking form + API writing `reservations`/`guests` to MySQL; desktop polls and displays new online reservations
3. **Chat:** Socket.io chat widget; AI first reply; human escalation flag; manager view
4. **Desktop chat surface:** Swing app shows new chat messages and lets staff reply

### Non-goals for v1.5
- Mobile push notifications, SMS, email (chat is in-app/web only)
- Firebase or any third-party messaging service
- Payment processing through the portal (deposits/payments remain desktop-side)

 