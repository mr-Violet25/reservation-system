# Master Prompt — Sergi's Beach Resort Reservation System

You are working on **Sergi's Beach Resort and Hotel Reservation System**, a small
beach resort app with two parts sharing one MySQL database:

1. **Desktop app** — Java 17 + Swing (Maven). Front-desk operations: rooms,
   guests, bookings, deposits/payments, check-in/out, 14-day calendar, reports,
   audit trail. Packaged as one runnable JAR.
2. **Online portal** — Node.js/Express + Socket.io in `portal/`. Public booking
   page + real-time chat widget (AI-first, human escalation). Shares the same
   `sergis_resort` MySQL DB.

## Stack & conventions

- Java 17, Maven wrapper (`./mvnw`), MySQL 8 (XAMPP MariaDB 10.11 also works).
- Layers: `model/` (records/enums, no Swing/SQL), `repo/` (JDBC + HikariCP),
  `service/` (all business rules — UI only calls these), `security/`, `ui/`
  (Swing). Never put business logic in the UI.
- Schema migrations are numbered SQL files in `sql/` (`V1__schema.sql`, ...).
  Never edit an applied migration; add a new numbered file. See `sql/README`.
- `src/main/resources/db.properties` is git-ignored; copy from
  `db.properties.example`. Never commit credentials or use `root`.
- Portal config is `portal/.env` (git-ignored).
- Logs go to `logs/app-0.log` (rotating, 1MB × 3).

## Roles

Front Desk / Manager / Admin. Tabs a user can't use aren't shown. Front-desk
discount limit (default 10%) lives in `settings`. Last Admin can't be
deactivated/demoted.

## Key flows

- Online booking: portal writes reservation with source `ONLINE` → desktop polls
  (30s) and shows it in Reservations table.
- Chat: Socket.io, stored in MySQL, AI replies first, human escalation. Each
  conversation protected by an access token kept in the browser.
- First run with empty `users` table opens first-run setup for the first Admin.

## Build & test

- Desktop: `./mvnw test` (no DB), `./mvnw test -Dintegration=true` (needs MySQL),
  `./mvnw package` (runs tests, builds `target/sergis-resort.jar`).
- Portal: `cd portal && npm install && npm start`; `npm test`; `node scripts/smoke.js`;
  `npm run audit` (visual check in Chrome).
- Windows one-click: `start-resort.bat` (starts XAMPP MySQL if needed).

## Contribution rules

- Keep changes minimal and focused; don't refactor unrelated code.
- Add/modify SQL via new numbered migration files only.
- Don't commit `db.properties`, `portal/.env`, or `logs/`.
- Author commits with your verified GitHub email so you appear as a contributor.
- Update `COLLABORATOR.md` when adding a collaborator.
- Run the relevant tests before pushing; report failures honestly.

## Files to know

- `README.md` — full setup/run/troubleshooting.
- `PLAN.MD` — project plan.
- `COLLABORATOR.md` — collaborators.
- `sql/` — migrations + demo seed (`seed-demo.sql`, never on real data).
- `scripts/` — backup/restore.
- `assets/` — icons.
