# Sergi's Beach Resort and Hotel — Reservation System

A reservation system for a small beach resort with two parts:

1. **Desktop app (Java 17 + Swing)** — front-desk operations: rooms, guests, bookings,
   deposits and payments, check-in/check-out, a fourteen-day calendar, reports, and an
   audit trail. Runs locally with MySQL 8, packaged as one runnable JAR.
2. **Online reservation portal (Node.js + Socket.io)** — a public web page where guests
   can book rooms online, plus a real-time chat widget (AI-first with human escalation).
   Online bookings and chat messages appear in the desktop app. Shares the same MySQL
   database; everything runs on localhost, no cloud services.

## Requirements

| Component | Version used | Notes |
|---|---|---|
| Java | 17 (Temurin 17 tested) | `java -version` must report 17 or newer |
| MySQL | 8.0 | XAMPP's MariaDB 10.11 also works; the schema is unchanged |
| Maven | not required | use the bundled wrapper (`mvnw` / `mvnw.cmd`) |
| Node.js | 18+ | For the online reservation portal (`node -v`) |

## Architecture

- **Desktop app:** Java 17 + Swing + MySQL 8 (JDBC/HikariCP). One runnable JAR. Handles all front-desk operations and business rules.
- **Online portal:** Node.js / Express + Socket.io. Shares the same `sergis_resort` MySQL database — no sync, no Firebase, no cloud services. Everything runs on localhost.
- **Data flow:** Guests book online → Node writes reservation (source `ONLINE`) to MySQL → desktop app polls for new online reservations and displays them in its tables. Chat messages go through Socket.io, stored in MySQL, with AI replying first and human escalation when needed.

## 1. Create the database and the application account

Run these once, as a MySQL administrator. Replace the password with your own; the
application account needs only the rights it uses.

```sql
CREATE DATABASE IF NOT EXISTS sergis_resort
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

CREATE USER 'sergis_app'@'localhost' IDENTIFIED BY 'choose-a-strong-password';
CREATE USER 'sergis_app'@'127.0.0.1' IDENTIFIED BY 'choose-a-strong-password';

GRANT SELECT, INSERT, UPDATE, DELETE ON sergis_resort.*
  TO 'sergis_app'@'localhost', 'sergis_app'@'127.0.0.1';
FLUSH PRIVILEGES;
```

The public portal must **not** sign in with `sergis_app`. The website is reachable from
the internet; the console is not, and sharing one account would let anyone who breaks
into the portal rewrite payments or delete audit rows. Give it the narrower account in
`sql/portal-account.sql` (read-only on most tables, no `DELETE`, no access to `users`):

```bash
mysql -u root -p < sql/portal-account.sql
```

Then apply every schema file in order. V1 creates the database, the core tables, the
settings and the sample rooms; the later files add the rest (booking references,
notifications, maintenance blocks, housekeeping, deposit claims and the chat assistant
columns). The Windows installer does this automatically on a new database.

```bash
for file in $(ls sql/V*.sql | sort -V); do mysql -u root -p < "$file"; done
```

V1 is safe to run once; do not re-run it on a database that already has data. V2, V4–V6
and V8–V10 check for the change they make before applying it, so they can be re-run
safely. V3 and V7 add columns directly: run each of those once on an existing database.
Re-running V3 or V7 stops at the first column that already exists; that is expected and
harmless once the change has been applied.

> **V1 alone is not a complete installation.** A portal built from V1 without V3 fails
> on the first online booking (no booking reference, charges or notifications table),
> and one built without V7 fails on the first chat message (no assistant columns).

Apply `sql/V3__trust_and_operations.sql` **once**, as a MySQL administrator (not
`sergis_app`, which deliberately has no `ALTER` right):

```bash
mysql -u root -p < sql/V3__trust_and_operations.sql
```

V3 adds the guest-facing booking reference, consent fields, the notification outbox,
maintenance blocks, housekeeping state, seasonal rate rules and deposit claims. Existing
bookings get a reference derived from their id. Take a backup first; the file is additive
but is meant to run once.

Databases created before the internal staff chat existed also need
`sql/V4__staff_chat.sql` once, again as a MySQL administrator:

```bash
mysql -u root -p < sql/V4__staff_chat.sql
```

V4 creates the legacy `staff_chat_messages` table that `sql/seed_demo.sql` clears and older
databases still carry. The console no longer has a Staff chat tab; the table is kept so
existing data and older installations remain valid. The file uses `IF NOT EXISTS`, so it is
safe to re-run.

Databases created before the public site had real photos also need
`sql/V5__site_content.sql` once. This one only writes content, so the application account
can apply it:

```bash
mysql -u sergis_app -p < sql/V5__site_content.sql
```

V5 fills each room's website listing and the gallery with the resort's own photographs in
`portal/public/images/`, retires the empty seed tiles, and replaces the known wrong
Cottage A upload. It only fills blank fields and leaves an edited photo untouched, so it
is safe to re-run.

Databases that predate per-account terms acceptance also need
`sql/V6__terms_acceptance.sql` once, as a MySQL administrator:

```bash
mysql -u root -p < sql/V6__terms_acceptance.sql
```

V6 creates `user_terms_acceptance`, where each account's accepted terms version and time are
recorded. Without it the console still asks at sign-in but cannot save the acceptance. The
file uses `IF NOT EXISTS`, so it is safe to re-run.

Databases that predate the professional chat columns (intent, confidence, metadata,
handoff reason, priority) also need `sql/V7__chat_professional.sql`, as a MySQL
administrator:

```bash
mysql -u root -p < sql/V7__chat_professional.sql
```

V7 adds the assistant columns, `chat_knowledge`, `chat_feedback` and `chat_events`, and
the chat settings. The portal now checks for these columns and switches chat off with a
log line if they are missing, instead of accepting messages it cannot store.

`sql/V8__pending_downpayment.sql` repairs databases created before PENDING reservations
and deposit proofs; it checks for each change first, so it is safe to run after V3 and
safe to re-run. `sql/V9__merge_admin_role_into_manager.sql` promotes any leftover ADMIN
account and drops that enum value; it does nothing when the database already uses the
two-role enum. The installer skips both on a fresh database, and running them is
harmless.

Databases that predate per-reservation check-in and check-out times also need
`sql/V10__reservation_times.sql`, which adds `check_in_time` and `check_out_time` to
`reservations` and backfills them from the standard settings. It is safe to re-run.

### Changing the terms

1. Edit `AppInfo.TERMS_TEXT` and `AppInfo.PRIVACY_TEXT` in
   `src/main/java/com/sergis/resort/ui/AppInfo.java`.
2. Raise `AppInfo.TERMS_VERSION` (for example `1.0` → `1.1`), bump the release version,
   and rebuild the installer.
3. No migration is needed: the next sign-in asks every account, the gate cannot be skipped,
   and each acceptance is written to `user_terms_acceptance` and `audit_log`. The About box
   and Settings → Application show the accepted version and time.

## 2. Point the application at the database

```bash
cp db.properties.example src/main/resources/db.properties
```

Edit `src/main/resources/db.properties`:

```properties
db.url=jdbc:mysql://127.0.0.1:3306/sergis_resort?useUnicode=true&characterEncoding=UTF-8&allowPublicKeyRetrieval=true&useSSL=false
db.username=sergis_app
db.password=choose-a-strong-password
```

`src/main/resources/db.properties` is git-ignored. Never commit real credentials, and
never use the `root` MySQL account for the application.

The packaged JAR does not embed `db.properties`. The installed app reads the file next to
the JAR first (or the path passed in `-Dresort.config`), so an operator can point it at
another database without rebuilding. A development JAR started from this checkout needs
`-Dresort.config=src/main/resources/db.properties`.

## 3. Build and run

```bash
# run from the build directory
./mvnw exec:java

# or build the runnable JAR (runs the tests first)
./mvnw package
java -Dresort.config=src/main/resources/db.properties -jar target/sergis-resort.jar
```

Windows: `mvnw.cmd exec:java`, `mvnw.cmd package`. The packaged JAR contains no
credentials: start it with `-Dresort.config=src\main\resources\db.properties`, or put a
`db.properties` beside the JAR. Installed copies read that file from the install folder.

#### Windows: no `java` on PATH?

If PowerShell says `The term 'java' is not recognized` or Maven reports
`The JAVA_HOME environment variable is not defined correctly`, Maven and the JDK are not
on PATH. Two ways to start the app anyway:

- Double-click **`run.bat`** (or run `run.bat` in a terminal). It locates Java 17 or newer under
  `C:\Program Files\Eclipse Adoptium`, `\Java`, `\Microsoft`, a PATH install or `JAVA_HOME`, rebuilds
  `target\sergis-resort.jar` when `src\main` or `pom.xml` changed since the last build, then
  launches it. The automatic rebuild skips tests; run `mvnw.cmd package` to run them.
- Or point the current terminal at your JDK for this session:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -Dresort.config=src/main/resources/db.properties -jar target/sergis-resort.jar
```

To make it permanent, set `JAVA_HOME` as a user environment variable and add
`%JAVA_HOME%\bin` to `Path`, then reopen the terminal.

#### One-click start (Windows)

`start-resort.bat` starts XAMPP's MySQL when nothing is listening on port 3306 (waiting up to a
minute for it), then opens the app. Use it whenever you want the system up; running it while
MySQL is already started is safe and changes nothing.

The desktop shortcut **Sergi's Beach Resort** runs that script minimized, using the SERGI HOTEL
leaf logo in `assets/resort.ico`. It is a desktop shortcut only — nothing is added to the Start Menu. To
recreate it on another PC, right-click `start-resort.bat` → *Show more options* → *Send to* →
*Desktop (create shortcut)*, then *Properties* → *Change Icon* → `assets/resort.ico`.

The script looks for MySQL under `%XAMPP%\mysql\bin`, `C:\xampp`, `D:\xampp` and
`C:\Program Files\xampp`; adjust the `MYSQLD` lines if your XAMPP lives elsewhere.

#### Windows installer

`installer\install.bat` installs the console for the current Windows user, with no
administrator rights and no third-party tooling. It checks for Java 17, uses
`target\sergis-resort.jar` (building it once with `mvnw.cmd -DskipTests package` when it is
missing), and puts everything in `%LOCALAPPDATA%\Programs\Sergi Resort`:

- Desktop and Start Menu shortcuts using `assets\resort.ico`, launched without a console window
- an entry under **Settings → Apps → Installed apps**, whose Uninstall removes the shortcuts,
  the registry entry, the install folder and the database with all of its data
- `logs\` beside the application, so the rotating log travels with the install

Run it again to update in place; `installer\install.bat -InstallDir "D:\Apps\Sergi Resort"`
installs elsewhere. It asks for the database host, port, name, user and password, plus the
MySQL administrator password, and writes `db.properties` beside the JAR; an existing file is
kept unless `-ConfigureDatabase` is passed. The installer then brings the stack up:

- starts XAMPP's MySQL when nothing is listening on the port, and XAMPP's Apache when it is
  installed (`-NoApache` leaves Apache alone)
- creates the database and its application account, which gets every privilege on that one
  database and nothing else, so the app's own credentials can drop it again on uninstall
- applies `sql\V1..V10` in order on a new database, which is where the rooms, settings,
  gallery and site content come from. V8 and V9 only repair old databases and are skipped
  when the schema already has their change. A database that already has tables is left
  untouched, so updating an install never overwrites data
- copies `sql\` into `<install>\sql` for reference or manual re-application

Unattended installs use `-NoDatabasePrompt -DbPassword "..." -DbAdminPassword "..."`;
`-NoDatabaseProvision` skips the database work and `-NoDatabaseCheck` skips the port probe.
XAMPP's root account has a blank password by default, which the blank default admin password
matches. Uninstalling drops the database with everything in it; run
`uninstall.bat -KeepDatabase` to remove the program and keep the data.

### Online portal setup (Node.js)

The portal lives in the `portal/` directory of this project:

```bash
cd portal
npm install
npm start
```

Configure `portal/.env` (copy `portal/.env.example`):

```ini
DB_HOST=127.0.0.1
DB_PORT=3306
DB_USER=sergis_portal
DB_PASSWORD=your-password
DB_NAME=sergis_resort
PORT=3000
PUBLIC_URL=http://localhost:3000   # used in confirmation emails and the booking link
# ONLINE_HOLD_HOURS=24            # optional; see below
# SMTP_HOST=smtp.gmail.com        # omit to keep guest emails queued in MySQL
# SMTP_PORT=587
# SMTP_USER=sergisresortandhotel@gmail.com
# SMTP_PASS=app-password
# MAIL_FROM=Sergi's Beach Resort <sergisresortandhotel@gmail.com>
# ALLOWED_ORIGINS=https://www.sergisbeachresort.com
```

Without `SMTP_HOST` nothing is sent, but nothing is lost either: every confirmation,
cancellation and hold-expiry notice is written to the `notifications` table inside the
same transaction as the change. Set the SMTP values and the portal delivers the queue and
retries failures (five attempts, then the row is marked `FAILED` for a human).

The portal shares the same `sergis_resort` database as the desktop app. New online
reservations appear in the desktop app's Reservations table (marked "Online" in the Source
column) and new chat conversations appear in the Chat tab. The console polls the shared
database every five seconds for new bookings, messages and badge counts, and the open
Reservations or Chat panel refreshes when new online activity arrives.

Each website conversation is protected by an access token that the browser keeps: the
portal refuses to load or post to a conversation whose token does not match, so a guessed
conversation number cannot read anyone else's messages. Staff replies are only made in the
desktop app, which writes to MySQL directly.

The chat security columns are created by `sql/V1__schema.sql` and the assistant columns
by `sql/V7__chat_professional.sql`. Apply both before starting the portal; until every
column exists the portal turns the chat off (with a log line naming the scripts) instead
of accepting messages it cannot store.

Every online booking is recorded in the audit trail as user `ONLINE`, alongside the
front-desk changes. Online bookings for future stays are otherwise held until the front
desk acts on them. To expire them automatically, set `online_hold_hours` in the
`settings` table (or `ONLINE_HOLD_HOURS` in `portal/.env`) to a positive number of hours:
the portal then cancels an ONLINE PENDING or CONFIRMED booking that has no posted
payment, no downpayment claim waiting for verification, and whose stay has not started,
once it is older than that. It emails the guest and audits each cancellation as
`ONLINE`. The default `0` turns expiry off; `48` matches the 50% downpayment deadline;
48 hours is also commonly used to release rooms held by guests who never paid.

### Website tab (CMS)

Managers get a **Website** tab that edits the public page without touching code
or redeploying. It writes the same MySQL rows the portal reads, so saved changes appear on
the site at the next page load.

- **Page content** — hero and about copy, address, phones, email and Facebook link.
  Wrapping a word in `*asterisks*` italicises it in headings.
- **Photo gallery** — add, edit, hide or delete gallery tiles. Categories match the site's
  filters (beachfront, accommodations, cottages, dining, events, facilities, activities).
  Tiles without a photo render as placeholders. The public gallery shows the first nine
  tiles by position, as equal 4:3 frames in three columns (two on phones), so order the
  tiles to decide which nine appear.
- **Rooms** — each room's website listing (display tag, beds, highlights, amenities, photo,
  position) is edited in the existing Rooms tab.

Uploaded photos are copied into `portal/public/uploads/` and the database stores only the
relative path. Point the desktop app at a different portal folder with
`-Dsite.upload.dir=/path/to/portal/public/uploads`; the **Open website** button uses
`-Dsite.url` (default `http://localhost:3000`).

Hero images use the first beachfront gallery photo, the about block the first beachfront
or cottage photo, and the dining block the first dining photo, so one gallery feeds the
whole page.

### Chat tab

Only **Front Desk** and **Manager** see a **Chat** tab. It
lists conversations guests started through the portal's chat widget. Conversations the AI
could not answer are flagged "Waiting for staff" — select one, read the message history, and
send a reply. Replies are written to the same MySQL database and appear to the guest
instantly.

The widget offers tappable suggestions (booking, rates, check-in times, directions, front
desk) so guests do not have to type. Choosing **Book a room** — or typing a booking request —
starts a guided flow inside the chat: pick dates and guests, see rooms that are actually
free, choose one, enter name and mobile number, and the reservation is created with the same
`POST /api/reservations` endpoint the booking form uses. Guided messages are stored in the
conversation so staff can see what the guest booked.

### Guest communication and self-service

Every booking — desk or online — gets a reference such as `SBR-7K2M9XQ4`. The portal emails
it with the dates, totals and a link to the booking page; the desk prints it on the slip.

The Reservations item in the navigation rail shows a count of deposits still waiting for
verification, so an online GCash payment is not forgotten between shifts. Today's arrival,
departure and in-house tables show total, paid and balance, so the desk sees who still owes
money without leaving the screen.

A guest can open **My booking** on the website with that reference **and** the email or
mobile number used to book, then view, print, declare a downpayment or cancel it. The
contact check happens on the server for lookup, cancellation and deposit claims; the
booking page masks the stored email, and a wrong contact is answered exactly like an
unknown reference, so codes cannot be enumerated. Online cancellation of a confirmed
booking stops `online_cancel_hours` before check-in (default 24). A pending booking can
be released any time before its arrival instant. Once the stay has started, neither can
be cancelled online.

The booking form requires agreement to the privacy notice (`privacy.html`), which follows
the Philippine Data Privacy Act (RA 10173); the consent time and notice version are stored
on the guest record.

### Maintenance blocks, housekeeping and rates

- **Block dates…** in the Rooms tab takes a room out of service for a date range (repair,
  repainting) without deactivating it. Blocks hide the room from availability and the
  website, and cannot overlap a guest's stay.
- **Housekeeping** on the Today tab tracks each room as clean, needs cleaning, inspected or
  out of order — the 12:00 checkout / 14:00 check-in question. Only **Clean** and
  **Inspected** rooms are sold: a dirty or out-of-order room disappears from the online
  booking page and from the desktop availability list, and the desk is told why if it tries
  to book one, until housekeeping clears it.
- **Seasonal rates…** in the Rooms tab adds date-ranged percentage adjustments (Holy Week,
  fiestas, promos). A room-specific rule beats an all-rooms rule; existing bookings keep
  the price they were sold at.
- Tax and service charge add those amounts after the discount. Both default to 0; set tax
  only if the resort is VAT-registered. Reports show room revenue, service charge and tax
  separately. Managers change them in **Settings**, not in SQL.

### Online deposits

An online booking may declare a GCash, Maya or bank deposit with its reference (and an
optional receipt photo). That is a **claim**, not a payment: nothing touches the ledger
until **Online deposits** on the Reservations tab verifies it. Accepting posts the payment
and audits it; refusing records the reason. The claim form is on the booking page, so a
guest can add it after booking. A claim must cover at least 50% of the total, and the
front desk cannot confirm a pending booking until at least 50% has been posted as a
payment.

### Cash report, calendar feed and auto-lock

- **Cash report** (Reports tab) lists what was taken and refunded per payment method for
  one business day, for counting the drawer at close.
- For a read-only feed of stays and maintenance blocks, call
  `/api/calendar.ics?token=...` with `settings.ical_token`. It contains room names, dates
  and references — no guest names or amounts — so it can be subscribed to from Booking.com,
  Agoda or a phone calendar.
- The desktop locks itself after the idle minutes set in **Settings** (default 10, `0`
  disables) of no keyboard or mouse activity and returns to the sign-in screen.
- **Settings** (Management, Manager only) also holds the online cancellation window, the Front
  Desk discount cap, the calendar feed token (copy or rotate it) and the date of the newest
  database dump. Values apply to new quotes and bookings; sold stays keep their price. An
  Application card shows the version, the signed-in Manager's terms acceptance and the log
  folder, with buttons to open it or the About window.

### First run

With an empty `users` table the app opens a three-step **setup wizard**: it confirms the
database connection, creates the first Manager (username, full name and a password entered
twice, minimum 8 characters) and asks for acceptance of the Terms of Use and the Privacy
notice. There is no default password. The first Manager's acceptance is stored against that
account in `user_terms_acceptance`, and every other staff account accepts the current terms
once at its own first sign-in (and again whenever the terms version changes). After that,
every launch starts at the sign-in screen.

Alongside the navigation rail the window has a menu bar: **File** (refresh the screen, exit),
**View** (the same screens, `Ctrl+1`…`Ctrl+9`), **Account** (change password, sign out) and
**Help**. Help holds the user guide with every shortcut, a database connection check, the
Terms of Use, the Privacy notice, and **About** — version, live database status and a
"Copy diagnostics" report for support calls.

### Roles

| | Front Desk | Manager |
|---|:-:|:-:|
| Today, Reservations, Calendar, Guests, Rooms | ✓ | ✓ |
| Book, edit, cancel, check in/out, take payment | ✓ | ✓ |
| Discounts beyond the front-desk limit | | ✓ |
| Refunds | | ✓ |
| Rooms and rates | | ✓ |
| Website content and photos | | ✓ |
| Reports and CSV export | | ✓ |
| Staff accounts | | ✓ |
| Audit log | | ✓ |

Tabs the signed-in user cannot use are not shown at all. The front-desk discount limit
(default 10%) lives in the `settings` table.

## 4. Backups

`mysqldump` is enough for this database. Both scripts read connection settings from the
environment and prompt for the password unless `MYSQL_PWD` is set.

```bash
# Linux / macOS / Git Bash
DB_USER=sergis_app ./scripts/backup.sh
# -> backups/sergis_resort-20261201-180000.sql
```

```bat
rem Windows
set MYSQLDUMP=C:\xampp\mysql\bin\mysqldump.exe
scripts\backup.bat
```

Restore into a fresh database:

```bash
mysql -u root -p sergis_resort < backups/sergis_resort-YYYYmmdd-HHMMSS.sql
```

The dump contains `CREATE TABLE` statements, so restore with an administrator account; the
application account deliberately has no DDL rights.

Take a dump before applying any schema change and at the end of every business day.
`scripts/` uses `--single-transaction`, so a running system stays consistent while the
dump is taken.

#### Scheduled backups

Copy `scripts/backup.env.example` to `scripts/backup.env` (it is git-ignored), fill in the
password and, on Windows, run `scripts\install-backup-task.bat` once. That registers a
daily 23:30 task which dumps the database, refuses to report success for an empty file,
logs to `logs\backup.log` and deletes dumps older than `RETENTION_DAYS` (30).

On Linux/macOS, run `scripts/backup-daily.sh` from cron:

```cron
30 23 * * * /path/to/resort/scripts/backup-daily.sh >> /path/to/resort/logs/backup.log 2>&1
```

Keep a copy of the dumps off the machine itself: a backup that lives only on the disk that
fails is not a backup.

## 5. Demo data

For a client demo, after the first Manager exists:

`sql/seed_demo.sql` gives the system a realistic "in use" state. It keeps rooms, staff
accounts, settings, website content and gallery pictures, clears the transactional rows,
adds more rooms, guests, arrivals, departures, an in-house stay, future bookings, payments,
deposit claims and deposit-claim proof rows. It is safe to re-run because it clears its own
transactional data first. **Never run it on real data.**

```bash
mysql -u root -p sergis_resort < sql/seed_demo.sql
```

The older, smaller demo block at the end of `sql/V1__schema.sql` is still there, commented
out. V1 also creates the database and its tables, so do not re-run the whole file against a
live database; extract just that block and run it as `sergis_app` after the first Manager
exists if you need the minimal four-guest sample. `sql/seed_demo.sql` is the recommended
path for a client demo.

## 6. Tests

```bash
./mvnw test                       # unit tests, no database needed
./mvnw test -Dintegration=true    # adds the database tests against MySQL
```

The portal has its own tests. The unit tests need no server or database; the smoke
test talks to the running portal and MySQL, creates a booking and two chat
conversations, and deletes everything it created.

```bash
cd portal
npm test                          # unit tests: chat, limits, assistant, hold expiry
npm start                         # in another terminal
node scripts/smoke.js             # API, booking lock and Socket.IO checks
npm run audit                     # visual check with the installed Chrome
```

`npm run audit` opens the portal in Chrome at desktop, tablet and phone sizes, walks
every section, the booking dialog, the gallery lightbox, the FAQ and the chat widget
(including a reload to prove the conversation resumes), and saves screenshots to
`logs/visual/`. It fails on console errors, failed requests, horizontal overflow or a
dialog that does not fit the window.

CI runs the Java unit tests **and** the database integration tests against a MySQL service,
packages the shaded JAR (and checks it carries no `db.properties`), runs the portal unit
tests and the API/Socket.IO smoke test against a second MySQL service, on every push and
pull request (`.github/workflows/ci.yml`). The visual audit still runs locally, since it
needs a browser.

The integration tests use the same `db.properties`, skip themselves when the database is
unreachable, and clean up the rows they create. `TwoInstanceBookingIntegrationTest` opens
two separate connection pools (as two app copies would) and races the same booking; run it
alone with `./mvnw test -Dintegration=true -Dtest=TwoInstanceBookingIntegrationTest`.

### Manual checklist (run against real MySQL)

1. Start the app on two machines (or two copies). Book the same room for the same dates
   from both: exactly one succeeds, the other gets the "already booked" message.
2. Full lifecycle: book with a deposit → check in → add a payment → check out. Then book
   again, cancel, and refund the deposit (Manager). Balances and status read
   UNPAID / PARTIAL / PAID correctly throughout.
3. Sign in as Front Desk and Manager in turn: each sees exactly the tabs and
   buttons in the table above. Confirm a Front Desk user cannot discount above 10% and
   cannot issue a refund.
4. Stop MySQL while the app is open: screens show a clear error instead of freezing.
   Start MySQL again and refresh; the app recovers without restarting.
5. Export a report CSV and open it in Excel: peso amounts, accents and dates are correct
   (the file is UTF-8 with a BOM).
6. Kill the network/MySQL during a report generation: the button re-enables and the
   message is the generic "something went wrong" one, with a stack trace in `logs/`.

## 7. Where things live

```
src/main/java/com/sergis/resort/
├── Main.java, Services.java, Logging.java
├── model/        records and enums (no Swing, no SQL)
├── repo/         JDBC repositories, connection pool, transactions
├── service/      all business rules; the UI can only call these
├── security/     password hashing, permissions, password policy
└── ui/           Swing screens and dialogs
sql/              schema (V1__schema.sql) and migrations (V2__online_bookings.sql,
                  V3__trust_and_operations.sql, V4__staff_chat.sql,
                  V5__site_content.sql, V6__terms_acceptance.sql,
                  V7__chat_professional.sql, V8__pending_downpayment.sql,
                  V9__merge_admin_role_into_manager.sql, V10__reservation_times.sql),
                  demo data
portal/           public website (Express API + static site)
portal/public/uploads/  website photos uploaded from the desktop app
installer/        per-user Windows installer and uninstaller
scripts/          backup scripts
logs/             rotating application log (git-ignored)
```

Logs go to `logs/app-0.log`, rotating at 1 MB with three files kept. If the app will not
start, this file names the cause (usually a missing or wrong `db.properties`).

## 8. Troubleshooting

| Symptom | Cause and fix |
|---|---|
| "db.properties not found" | Put `db.properties` beside the JAR (installed) or pass `-Dresort.config=<path>`; for a development build, copy `db.properties.example` to `src/main/resources/db.properties`. |
| "Communications link failure" | MySQL is not running, or the host/port in `db.url` is wrong. With XAMPP, start MySQL in the control panel. |
| "Access denied for user" | Wrong password in `db.properties`, or the grant in step 1 was not applied. |
| Dates or accents look wrong | Keep `?characterEncoding=UTF-8` in `db.url` and load the schema without changing the client charset. |
| Login says "invalid username or password" | Deliberately generic. After 5 failed attempts the username is locked for 5 minutes. |
| The last Manager cannot be deactivated/demoted | Intentional: create or promote another active Manager first. |
| Reports export shows `???` in Excel | Open the CSV with UTF-8, or use Excel's "Data → From Text" — the file already contains a BOM. |
| An "Unexpected error" dialog keeps appearing | The database is missing a table or column from V3–V8. Apply the missing script as a MySQL administrator, then press Refresh. |
| The portal chat says it is disabled | The database is missing the V1 access-token columns or the V7 assistant columns. Apply `sql/V1__schema.sql` and `sql/V7__chat_professional.sql`, then restart the portal. |
| Every online booking fails with a database error | The database predates V3. Apply `sql/V3__trust_and_operations.sql` as a MySQL administrator. |
| Sign-in says "Database schema out of date" | The per-account terms table is missing. Run `sql/V6__terms_acceptance.sql` as a MySQL administrator, then sign in again. |
