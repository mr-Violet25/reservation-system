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

Then load the schema as that account (it creates the database, all tables, settings
and the sample room list) — a single file:

```bash
mysql -u sergis_app -p < sql/V1__schema.sql
```

The whole schema lives in that one file, so a new machine only needs this single
script. It is safe to run once; do not re-run it on a database that already has data.

A database created before the guest lookup indexes existed only needs the small
migration `sql/V2__online_bookings.sql`, which adds them and the `online_hold_hours`
setting. It is safe to re-run.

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

## 3. Build and run

```bash
# run from the build directory
./mvnw exec:java

# or build the runnable JAR (runs the tests first)
./mvnw package
java -jar target/sergis-resort.jar
```

Windows: `mvnw.cmd exec:java`, `mvnw.cmd package`. The JAR embeds `db.properties` at
build time, so rebuild after changing it.

#### Windows: no `java` on PATH?

If PowerShell says `The term 'java' is not recognized` or Maven reports
`The JAVA_HOME environment variable is not defined correctly`, Maven and the JDK are not
on PATH. Two ways to start the app anyway:

- Double-click **`run.bat`** (or run `run.bat` in a terminal). It locates a JDK 17 under
  `C:\Program Files\Eclipse Adoptium`, `\Java` or `\Microsoft`, rebuilds
  `target\sergis-resort.jar` when `src\main` or `pom.xml` changed since the last build, then
  launches it. The automatic rebuild skips tests; run `mvnw.cmd package` to run them.
- Or point the current terminal at your JDK for this session:

```powershell
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -jar target/sergis-resort.jar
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

### Online portal setup (Node.js)

The portal lives in the `portal/` directory of this project:

```bash
cd portal
npm install
npm start
```

Configure `portal/.env`:

```ini
DB_HOST=127.0.0.1
DB_PORT=3306
DB_USER=sergis_app
DB_PASSWORD=your-password
DB_NAME=sergis_resort
PORT=3000
# ONLINE_HOLD_HOURS=24      # optional; see below
```

The portal shares the same `sergis_resort` database as the desktop app. New online
reservations appear in the desktop app's Reservations table (marked "Online" in the Source
column) and new chat conversations appear in the Chat tab, both polled every 30 seconds.

Each website conversation is protected by an access token that the browser keeps: the
portal refuses to load or post to a conversation whose token does not match, so a guessed
conversation number cannot read anyone else's messages. Staff replies are only made in the
desktop app, which writes to MySQL directly.

The chat access columns are created by `sql/V1__schema.sql` (the single schema file).
Apply that file before starting the portal; until its chat columns exist the portal turns
the chat off (with a log line naming the script) instead of falling back to
unauthenticated reads.

Every online booking is recorded in the audit trail as user `ONLINE`, alongside the
front-desk changes. Online bookings for future stays are otherwise held until the front
desk acts on them. To expire them automatically, set `online_hold_hours` in the
`settings` table (or `ONLINE_HOLD_HOURS` in `portal/.env`) to a positive number of hours:
the portal then cancels an ONLINE, CONFIRMED booking that has no payments and whose stay
has not started, once it is older than that. Each cancellation is audited as `ONLINE`.
The default `0` turns this off, because no email is sent when a booking expires.

### Website tab (CMS)

Managers and Admins get a **Website** tab that edits the public page without touching code
or redeploying. It writes the same MySQL rows the portal reads, so saved changes appear on
the site at the next page load.

- **Page content** — hero and about copy, address, phones, email and Facebook link.
  Wrapping a word in `*asterisks*` italicises it in headings.
- **Photo gallery** — add, edit, hide or delete gallery tiles. Categories match the site's
  filters (beachfront, accommodations, cottages, dining, events, facilities, activities).
  Tiles without a photo render as placeholders.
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

### Staff chat tab

Only **Front Desk** and **Manager** see a **Staff chat** tab, an internal channel for
front-desk staff to message the manager (for example, to escalate a customer request the
front desk cannot answer). Messages are stored in MySQL and polled every 30 seconds.

The widget offers tappable suggestions (booking, rates, check-in times, directions, front
desk) so guests do not have to type. Choosing **Book a room** — or typing a booking request —
starts a guided flow inside the chat: pick dates and guests, see rooms that are actually
free, choose one, enter name and mobile number, and the reservation is created with the same
`POST /api/reservations` endpoint the booking form uses. Guided messages are stored in the
conversation so staff can see what the guest booked.


### First run

With an empty `users` table the app opens **first-run setup** and asks for the first
Admin: username, full name and a password entered twice (minimum 8 characters). There is
no default password. After that, every launch starts at the sign-in screen.

### Roles

| | Front Desk | Manager | Admin |
|---|:-:|:-:|:-:|
| Today, Reservations, Calendar, Guests, Rooms | ✓ | ✓ | ✓ |
| Book, edit, cancel, check in/out, take payment | ✓ | ✓ | ✓ |
| Discounts beyond the front-desk limit | | ✓ | ✓ |
| Refunds | | ✓ | ✓ |
| Rooms and rates | | ✓ | ✓ |
| Website content and photos | | ✓ | ✓ |
| Reports and CSV export | | ✓ | ✓ |
| Staff accounts | | | ✓ |
| Audit log | | | ✓ |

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
mysql -u sergis_app -p sergis_resort < backups/sergis_resort-YYYYmmdd-HHMMSS.sql
```

Take a dump before applying any schema change and at the end of every business day.
`scripts/` uses `--single-transaction`, so a running system stays consistent while the
dump is taken.

## 5. Demo data

For a client demo, after the first Admin exists:

The optional demo data lives in a commented block at the end of `sql/V1__schema.sql`.
Uncomment and run that block (as `sergis_app` against `sergis_resort`) only after the
first Admin exists:

```bash
mysql -u sergis_app -p sergis_resort < sql/V1__schema.sql
```

(It is safe to re-run just the uncommented demo block; it adds four guests, an arrival
today, an in-house stay, a future booking and a cancelled booking with a deposit refund,
with dates relative to today.) Never run it on real data.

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

CI runs the Java unit tests and the portal unit tests on every push and pull request
(`.github/workflows/ci.yml`). The database integration, smoke and visual checks still run
locally, since they need MySQL and a running portal.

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
3. Sign in as Front Desk, Manager and Admin in turn: each sees exactly the tabs and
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
sql/              schema (V1__schema.sql), migration (V2__online_bookings.sql),
                  commented demo data
portal/           public website (Express API + static site)
portal/public/uploads/  website photos uploaded from the desktop app
scripts/          backup scripts
logs/             rotating application log (git-ignored)
```

Logs go to `logs/app-0.log`, rotating at 1 MB with three files kept. If the app will not
start, this file names the cause (usually a missing or wrong `db.properties`).

## 8. Troubleshooting

| Symptom | Cause and fix |
|---|---|
| "db.properties not found on the classpath" | Copy `db.properties.example` to `src/main/resources/db.properties`, then rebuild the JAR. |
| "Communications link failure" | MySQL is not running, or the host/port in `db.url` is wrong. With XAMPP, start MySQL in the control panel. |
| "Access denied for user" | Wrong password in `db.properties`, or the grant in step 1 was not applied. |
| Dates or accents look wrong | Keep `?characterEncoding=UTF-8` in `db.url` and load the schema without changing the client charset. |
| Login says "invalid username or password" | Deliberately generic. After 5 failed attempts the username is locked for 5 minutes. |
| The last Admin cannot be deactivated/demoted | Intentional: create or promote another active Admin first. |
| Reports export shows `???` in Excel | Open the CSV with UTF-8, or use Excel's "Data → From Text" — the file already contains a BOM. |
