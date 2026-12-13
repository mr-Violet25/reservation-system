---
name: reservation-check
description: Use when verifying that reservations still behave correctly after a change — dates and times, availability, double-booking, pricing, status transitions, check-in/check-out, online vs front-desk bookings, or the shared MySQL data. Triggers for requests such as Check the reservation logic; Verify bookings still work; Check for double bookings; Review the booking flow; Test check-in and check-out; Make sure the portal and desktop agree on availability.
license: none
metadata:
  author: PurpleDev
  version: 1.0.0
---

# Reservation Check

A repeatable way to prove the reservation system is still correct. Run the checks in
order and report each one as **PASS**, **FAIL**, or **SKIPPED (reason)**. Do not call a
check a pass when it was not run.

## 1. Invariants to check

Reservations are shared by the Java desktop app and the Node portal against one MySQL
database. Every change must keep these true in **both** code paths.

1. **Half-open stay interval.** A stay occupies `[check-in, check-out)`. A guest leaving
   on the 5th does not block a guest arriving on the 5th. After times are added, compare
   the full instants: checkout at 12:00 and check-in at 14:00 on the same date **do not
   overlap**; 14:00 and 15:00 do.
2. **Blocking statuses.** Only `PENDING` (online hold), `CONFIRMED` and `CHECKED_IN`
   block a room. `CANCELLED` and `CHECKED_OUT` release it.
3. **One source of truth per rule.** Availability is enforced by
   `ReservationService` + `JdbcReservationRepository` in Java and by
   `portal/src/routes/rooms.js` + `portal/src/routes/reservations.js` in the portal.
   If you change one, change the other and the SQL/date comparison identically.
4. **Nights are date-based.** Pricing uses the date difference (`ChronoUnit.DAYS` /
   `DATEDIFF`), never the clock time. Adding times must not change the night count,
   nightly rate, subtotal, service charge or tax.
5. **Pricing order.** Subtotal from nightly rates (seasonal rules applied per night),
   then discount, then service charge, then tax, each rounded `HALF_UP` to 2 places.
   The dialog quote and the saved total must match.
6. **Status transitions are guarded.** `updateStatus` only succeeds from the expected
   status (0 rows = someone else changed it first). Check-in requires the balance to be
   fully paid. Check-out only from `CHECKED_IN`. An in-house stay may only be shortened,
   and only by a Manager/Admin.
7. **Inventory gates.** Inactive rooms, `DIRTY`/`OUT_OF_ORDER` housekeeping, and
   `room_blocks` covering the stay all refuse the booking, in both clients.
8. **Audit in the same transaction.** Every booking, edit, cancellation, payment,
   check-in and check-out writes `audit_log` inside the same transaction; online actions
   use `user_id = NULL, username = 'ONLINE'`.
9. **Migrations.** Never edit an already-applied `sql/V1__schema.sql` in place for a live
   database. Add the next numbered file after the highest existing one and keep it safe
   to run twice. `sql/V10__reservation_times.sql` added the two time columns.
10. **Concurrency.** The `RoomRepository.lock(roomId)` + overlap re-check inside the
    transaction is what prevents double booking. Never move the overlap check outside it.

## 2. Fast checks (no database)

Run these first; they catch most regressions.

```bash
# All Java unit tests (in-memory repositories, no MySQL)
./mvnw -B -ntp test

# Reservation rules only
./mvnw -B -ntp test -Dtest=ReservationServiceTest

# Permissions around booking/check-in/check-out
./mvnw -B -ntp test -Dtest=PermissionMatrixTest
```

```bash
# Portal unit tests (pricing, slots, holds, chat, trust) — no server needed
cd portal && npm test
```

Read failures before changing anything. The in-memory
`src/test/java/com/sergis/resort/service/InMemoryReservationRepository.java` must mirror
the SQL overlap semantics exactly; when the real query changes, update the fake and its
tests in the same change.

## 3. Database checks (opt-in)

These need a reachable MySQL with the current schema (see `db.properties.example`). They skip themselves when the database is unavailable.

```bash
./mvnw -B -ntp test -Dintegration=true \
  -Dtest=DoubleBookingIntegrationTest
./mvnw -B -ntp test -Dintegration=true \
  -Dtest=TwoInstanceBookingIntegrationTest
```

They create a room/user/guest, race two bookings, and clean up their rows. A **skip**
message means the database was not reachable — that is not a pass.

Manual spot check after a migration:

```sql
-- No blocking stay may overlap another for the same room.
SELECT a.id, b.id
FROM reservations a
JOIN reservations b
  ON b.room_id = a.room_id AND b.id > a.id
WHERE a.status IN ('PENDING','CONFIRMED','CHECKED_IN')
  AND b.status IN ('PENDING','CONFIRMED','CHECKED_IN')
  AND a.check_in < b.check_out AND b.check_in < a.check_out;

-- Money must reconcile: total = discounted subtotal + service charge + tax.
SELECT id, subtotal, discount_percent, service_charge, tax_amount, total
FROM reservations
WHERE ABS(
  ROUND(subtotal * (100 - discount_percent) / 100, 2)
  + service_charge + tax + 0
  - total
) > 0.01;
```

## 4. End-to-end booking flow

Run the portal and the desktop app against the same database, then check:

1. **Portal → desktop.** Create an online booking; it appears as `PENDING` in the
   desktop reservations table with the right dates, times, room, guest, total and
   reference (`SBR-XXXXXX`).
2. **Double booking.** Try the same room and overlapping dates from the other client;
   it must be refused with a user-facing conflict message, not a stack trace.
3. **Back-to-back.** Book checkout 12:00 then check-in 14:00 on the same date; both
   must succeed. Book check-in 11:00 on the checkout date; it must fail.
4. **Check-in.** Refuse an unpaid balance; refuse early check-in for Front Desk; allow
   Manager/Admin early check-in only with a reason; the audit entry records it.
5. **Check-out.** Only from `CHECKED_IN`; after checkout the room becomes available for
   that date again.
6. **Refund/cancel.** Payments stay on record; cancellation reports the amount paid.
7. **Reports.** Occupancy/revenue totals still match the reservations for the range
   after times are introduced.

Portal smoke (needs the server and database):

```bash
cd portal
npm start                 # terminal 1: the portal
node scripts/smoke.js     # terminal 2: API, booking lock and Socket.IO checks
```

## 5. Files to read when a check fails

| Concern | Desktop (Java) | Portal (Node) | Database |
|---|---|---|---|
| Model / record | `model/Reservation.java`, `DateRange.java` | — | `sql/V1__schema.sql` |
| Booking rules | `service/ReservationService.java` | `routes/reservations.js` | — |
| Availability SQL | `repo/JdbcReservationRepository.java` | `routes/rooms.js` | indexes |
| Persistence / fake | `repo/JdbcReservationRepository.java`, `InMemoryReservationRepository.java` | — | — |
| UI entry / display | `ui/ReservationDialog.java`, `ReservationsTableModel.java`, `ReservationSlip.java`, `TodayPanel.java` | `public/booking.js`, `public/app.js` | — |
| Pricing | `ReservationService.price()` | `lib/pricing.js`, `routes/rooms.js` | — |
| Status transitions | `ReservationStatus.java`, `ReservationService` | `routes/reservations.js` | `status` ENUM |
| Emails / times | `SettingsService` | `lib/notifications.js`, `routes/reservations.js` | `settings` |

## 6. Reporting

For each check, state what was run and the result. Include the command and the failing
test/message when something fails. End with:

- **Verified:** the checks that actually ran and passed.
- **Not verified:** anything skipped or not runnable (missing DB, no portal server).
- **Risk:** any invariant above that the change could not be proven to preserve.
