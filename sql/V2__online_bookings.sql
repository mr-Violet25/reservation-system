-- Migration for databases created before the online-booking hardening changes.
--
-- New installations get everything here from sql/V1__schema.sql, so they do not
-- need to run this file. Apply it once to an existing database, as the
-- application account:
--
--   mysql -u sergis_app -p sergis_resort < sql/V2__online_bookings.sql
--
-- It is safe to run more than once: each index is created only when it is missing
-- and the setting is inserted only when absent.

USE sergis_resort;

-- The portal looks up repeat guests by email and phone; without these indexes
-- every online booking scans the whole guests table.
SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'guests'
      AND INDEX_NAME = 'idx_guest_email') = 0,
  'CREATE INDEX idx_guest_email ON guests (email)',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql := IF(
  (SELECT COUNT(*) FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'guests'
      AND INDEX_NAME = 'idx_guest_phone') = 0,
  'CREATE INDEX idx_guest_phone ON guests (phone)',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Hours an unpaid ONLINE booking may hold its room before the portal cancels it.
-- 0 (the default) keeps online bookings until the front desk acts on them.
INSERT IGNORE INTO settings (setting_key, setting_value)
VALUES ('online_hold_hours', '48');
