-- A separate, restricted database account for the public portal.
--
-- Why: the website is reachable from the internet, the desktop console is not. When both
-- sign in as the same MySQL user, anyone who breaks into the portal inherits every right
-- the console has: rewriting payments, deleting audit_log rows, changing staff accounts.
-- The account below sees only the tables the portal actually uses, can never delete a row,
-- cannot write to the payment ledger, cannot touch `users`, and has no DDL rights.
--
-- Run once as a MySQL administrator, after the schema exists:
--
--   mysql -u root -p < sql/portal-account.sql
--
-- Then set these in portal/.env (the console keeps its own sergis_app account):
--
--   DB_USER=sergis_portal
--   DB_PASSWORD=<the password set below>
--
-- Replace the placeholder password before the portal is reachable from outside this
-- machine. To rotate it later:
--
--   ALTER USER 'sergis_portal'@'localhost' IDENTIFIED BY 'new-password';
--   ALTER USER 'sergis_portal'@'127.0.0.1' IDENTIFIED BY 'new-password';
--
-- Both host entries are needed: a TCP connection to 127.0.0.1 matches '127.0.0.1', while
-- some clients resolve localhost through the socket and match 'localhost' instead.

USE sergis_resort;

CREATE USER IF NOT EXISTS 'sergis_portal'@'localhost' IDENTIFIED BY 'change-me';
CREATE USER IF NOT EXISTS 'sergis_portal'@'127.0.0.1' IDENTIFIED BY 'change-me';

-- Read-only reference data: availability, pricing, site copy and guest messages.
GRANT SELECT ON sergis_resort.rooms              TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.rate_rules         TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.settings           TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.room_blocks        TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.room_housekeeping  TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.site_content       TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.site_gallery       TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.room_site_content  TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT ON sergis_resort.chat_knowledge     TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- The balance is read to show what is still owed. The ledger itself belongs to the
-- console: a verified deposit is posted there by a staff member, never by the website.
GRANT SELECT ON sergis_resort.payments TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- A guest's downpayment is only a declaration until the front desk verifies it, so the
-- portal can add a claim and read back its state, but never mark one accepted.
GRANT SELECT, INSERT ON sergis_resort.deposit_claims TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- Bookings and the guest record behind them. The portal creates and cancels; it cannot
-- delete, so a guest can never erase history that the audit trail refers to.
GRANT SELECT, INSERT, UPDATE ON sergis_resort.reservations TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE ON sergis_resort.guests       TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- Guest chat.
GRANT SELECT, INSERT         ON sergis_resort.chat_messages TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE ON sergis_resort.conversations TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';
GRANT SELECT, INSERT         ON sergis_resort.chat_feedback TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- Queued guest email: the portal writes notifications and marks them sent.
GRANT SELECT, INSERT, UPDATE ON sergis_resort.notifications TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- The portal appends its own audit entries (online booking, cancellation, hold expiry).
-- INSERT only: the audit log is worthless if the component writing it can rewrite or
-- remove what it wrote earlier.
GRANT INSERT ON sergis_resort.audit_log TO 'sergis_portal'@'localhost', 'sergis_portal'@'127.0.0.1';

-- Deliberately not granted, even though the tables exist:
--   users            the website has no staff login and must never read password hashes
--   audit_log DELETE the audit trail is append-only from the portal's side
--   payments INSERT,UPDATE,DELETE
--                    only a staff member may post or refund money
--   reservations DELETE, guests DELETE
--                    cancelled bookings are kept, never removed

FLUSH PRIVILEGES;

-- Check what the account can do:
--   SHOW GRANTS FOR 'sergis_portal'@'127.0.0.1';
