# Client Demo Flow — Sergi's Beach Resort Reservation System

Use this as a 20-minute walkthrough for a client. Run it on a machine with MySQL
started and the demo data loaded (see README §5).

## Before the demo

1. Start MySQL (or run `start-resort.bat`).
2. Launch the app and sign in as a **Manager** so every screen is visible.
3. (Optional) Start the portal: `cd portal && npm start`, then open
   `http://localhost:3000`.
4. Load the demo data once as a MySQL administrator so Today and Reservations
   have sample stays:
   ```bash
   mysql -u root -p sergis_resort < sql/seed_demo.sql
   ```
   (This keeps rooms, staff, settings and website pictures and reseeds the
   transactional data. Never run it on real data.)

> Tip: `Ctrl+1` … `Ctrl+9` jump between the main screens, and `F5`
> refreshes the current screen.

## 1. Sign-in and first-run (2 min)

- Show the sign-in screen and the role badge (`MANAGER`).
- Mention the first-run wizard: database check, first Manager account,
  terms acceptance. There is no default password.
- Point out the menu bar: **File / View / Account / Help**, including the
  user guide (`F1`) and "Check database connection".

**Talking point:** each staff member has their own account and only sees the
tabs their role allows.

## 2. Today dashboard (3 min)

Open **Today**.

- Walk through the three tables: **Arrivals**, **Departures**, **In-house**.
- Show the **Housekeeping** panel (clean / needs cleaning / inspected /
  out of order) and explain that only clean/inspected rooms are sold.
- Note the totals: total, paid and balance per stay.

**Talking point:** the desk sees who owes money without leaving the screen.

## 3. New reservation and payment (4 min)

Open **Reservations**.

1. Click **New reservation**.
2. Pick a guest (or create one), choose dates, select an available room.
3. Save the booking — it receives a reference such as `SBR-7K2M9XQ4`.
4. Open the booking and **Record payment** (cash/GCash/Maya/bank).
5. Show the balance update and the printed slip with the reference.

**Talking point:** every booking gets a reference that the guest can use on
the website to view or cancel it.

## 4. Check-in and check-out (3 min)

Still in **Reservations** (or **Today**):

1. Show the scheduled arrival time on the row, then check in the arriving guest.
2. Add a late charge or payment if needed.
3. Check out the departing guest (an earlier time is allowed for a same-day departure).
4. Show the stay status moving through UNPAID / PARTIAL / PAID.

**Talking point:** balances and status stay correct through the whole
lifecycle, including refunds (Manager).

## 5. Rooms and availability (2 min)

Open **Rooms**.

- Show room list with housekeeping state.
- Open **Block dates…** to take a room out of service for maintenance.
- Open **Seasonal rates…** to add a date-ranged percentage adjustment.
- Explain that existing bookings keep the price they were sold at.

**Talking point:** maintenance and seasonal pricing never disturb confirmed
stays.

## 6. Guests and history (1 min)

Open **Guests**.

- Search a guest by name or mobile.
- Open their history to see past stays and payments.

## 7. Reports (2 min)

Open **Reports**.

- Run the **Cash report** for today (per payment method, for drawer count).
- Export a **CSV** and open it in Excel to show UTF-8 with BOM (peso
  amounts and accents intact).

## 8. Website content (CMS) (2 min)

Open **Website** (Manager).

- Edit hero/about copy (wrap a word in `*asterisks*` to italicise).
- Reorder or hide gallery tiles.
- Note that changes appear on the public site at the next page load, with
  no redeploy.

## 9. Online portal and chat (2 min)

With the portal running:

- Book a room on `http://localhost:3000` and show it appearing in the
  desktop **Reservations** table marked "Online" within five seconds.
- Open the **Chat** tab and reply to a guest conversation.

**Talking point:** online and desk bookings share one database; no sync
step.

## 10. Manager controls (1 min)

Open **Settings** and **Users**.

- Show tax/service-charge settings, the front-desk discount cap, the
  calendar feed token and idle auto-lock.
- Show user management and the **Audit log**.

## Wrap-up

- Mention backups: `scripts/backup.bat` / `scripts/backup.sh` and the
  daily scheduled task.
- Offer the About box and "Copy diagnostics" for support calls.