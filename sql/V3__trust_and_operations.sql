-- V3: guest communication, self-service booking lookup, maintenance blocks,
-- housekeeping, seasonal rates, deposit claims and the calendar feed.
--
-- Run this ONCE on a database created before these features existed. It is
-- additive: no existing row is changed except the reference backfill below.
-- Take a backup first. Tables use IF NOT EXISTS, but the column additions do
-- not, so re-running the file stops at the first existing column — that is
-- expected and harmless.

USE sergis_resort;

-- A short code the guest keeps: SBR-XXXXXXXX. Unique, so it doubles as the
-- reference on the phone and in the confirmation email.
ALTER TABLE reservations
  ADD COLUMN booking_reference VARCHAR(12) NULL,
  ADD COLUMN service_charge DECIMAL(10,2) NOT NULL DEFAULT 0,
  ADD COLUMN tax_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  ADD UNIQUE KEY uq_reservations_reference (booking_reference);

-- Consent to store contact details (Philippine Data Privacy Act, RA 10173).
ALTER TABLE guests
  ADD COLUMN consent_at TIMESTAMP NULL,
  ADD COLUMN consent_version VARCHAR(20) NULL;

-- Backfill older rows with a stable, code-like reference derived from the id.
UPDATE reservations
   SET booking_reference = CONCAT('SBR-', LPAD(id, 6, '0'))
 WHERE booking_reference IS NULL;

-- Outbox for guest notifications (email or SMS). The portal writes here inside
-- the same transaction as the booking; a worker sends it and records the result.
-- Keeping the message in the database means no guest notice is ever lost
-- because the mail server was down at that moment.
CREATE TABLE IF NOT EXISTS notifications (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  channel      ENUM('EMAIL','SMS') NOT NULL DEFAULT 'EMAIL',
  recipient    VARCHAR(190) NOT NULL,
  subject      VARCHAR(190) NOT NULL,
  body         TEXT NOT NULL,
  related_type VARCHAR(20) NULL,
  related_id   INT NULL,
  status       ENUM('QUEUED','SENT','FAILED','SKIPPED') NOT NULL DEFAULT 'QUEUED',
  attempts     INT NOT NULL DEFAULT 0,
  last_error   VARCHAR(300) NULL,
  created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  sent_at      TIMESTAMP NULL,
  INDEX idx_notifications_pending (status, created_at)
);

-- A room taken out of service for dates (repair, repaint, pest control).
-- Previously a room could only be deactivated for every date, forever, which
-- also hid it from the website.
CREATE TABLE IF NOT EXISTS room_blocks (
  id         INT AUTO_INCREMENT PRIMARY KEY,
  room_id    INT NOT NULL,
  start_date DATE NOT NULL,
  end_date   DATE NOT NULL,
  reason     VARCHAR(120) NOT NULL,
  created_by INT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_block_room FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE,
  CONSTRAINT fk_block_user FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL,
  CONSTRAINT chk_block_dates CHECK (end_date > start_date),
  INDEX idx_block_room_dates (room_id, start_date, end_date)
);

-- Housekeeping state per room, kept in its own table so the Room record (and
-- every construction site of it) stays unchanged.
CREATE TABLE IF NOT EXISTS room_housekeeping (
  room_id    INT PRIMARY KEY,
  status     ENUM('CLEAN','DIRTY','INSPECTED','OUT_OF_ORDER') NOT NULL DEFAULT 'CLEAN',
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  updated_by INT NULL,
  CONSTRAINT fk_hk_room FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE,
  CONSTRAINT fk_hk_user FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL
);

INSERT IGNORE INTO room_housekeeping (room_id, status)
SELECT id, 'CLEAN' FROM rooms;

-- Seasonal / weekend / holiday pricing. A stay night is priced by the most
-- specific active rule that covers it: a room rule beats an ALL rule, and among
-- rules of the same scope the one that starts latest wins.
CREATE TABLE IF NOT EXISTS rate_rules (
  id                 INT AUTO_INCREMENT PRIMARY KEY,
  name               VARCHAR(60) NOT NULL,
  room_id            INT NULL,              -- NULL = every room
  start_date         DATE NOT NULL,
  end_date           DATE NOT NULL,
  adjustment_percent DECIMAL(6,2) NOT NULL, -- +15 = peak, -10 = promo
  active             BOOLEAN NOT NULL DEFAULT TRUE,
  created_at         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_rate_rule_room FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE,
  CONSTRAINT chk_rate_rule_dates CHECK (end_date > start_date),
  INDEX idx_rate_rule_dates (start_date, end_date)
);

-- A deposit the guest says they paid online (GCash/Maya/bank). Nothing is
-- posted to the payment ledger until the front desk checks it, so a fake
-- reference cannot mark a booking as paid.
CREATE TABLE IF NOT EXISTS deposit_claims (
  id             INT AUTO_INCREMENT PRIMARY KEY,
  reservation_id INT NOT NULL,
  amount         DECIMAL(10,2) NOT NULL CHECK (amount > 0),
  method         ENUM('GCASH','MAYA','BANK_TRANSFER','CARD','OTHER') NOT NULL,
      reference      VARCHAR(60)  NOT NULL,
    proof          MEDIUMTEXT   NULL,
    status         ENUM('PENDING','ACCEPTED','REJECTED') NOT NULL DEFAULT 'PENDING',
  created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reviewed_by    INT NULL,
  reviewed_at    TIMESTAMP NULL,
  CONSTRAINT fk_claim_res  FOREIGN KEY (reservation_id) REFERENCES reservations(id) ON DELETE CASCADE,
  CONSTRAINT fk_claim_user FOREIGN KEY (reviewed_by) REFERENCES users(id) ON DELETE SET NULL,
  INDEX idx_claim_status (status)
);

-- Settings used by the features above. INSERT IGNORE keeps existing values.
INSERT IGNORE INTO settings (setting_key, setting_value) VALUES
  -- Percentage added to a booking total; 0 unless the resort is VAT-registered.
  ('tax_percent', '0'),
  -- Service charge shown separately from the room total.
  ('service_charge_percent', '0'),
  -- How many hours before check-in a guest may still cancel online.
  ('online_cancel_hours', '24'),
  -- Lock the desktop after this many idle minutes; 0 disables the lock.
  ('desktop_idle_minutes', '10'),
  -- Secret for the read-only calendar feed. Generated once per installation.
  ('ical_token', REPLACE(UUID(), '-', ''));
