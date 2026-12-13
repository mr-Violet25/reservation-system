-- V8: pending online bookings awaiting downpayment confirmation
-- Online bookings now start as PENDING and are confirmed by the front desk
-- once a 50% downpayment is verified. PENDING reservations still block rooms.
--
-- Safe to run more than once, and safe after sql/V3__trust_and_operations.sql,
-- which already creates deposit_claims.proof on current installations.

USE sergis_resort;

ALTER TABLE reservations
  MODIFY COLUMN status ENUM('PENDING','CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED')
  NOT NULL DEFAULT 'CONFIRMED';

-- Proof of the online downpayment (transaction reference screenshot / receipt),
-- stored as a base64 data URL so the front desk can view it before confirming.
SET @has_claims := (
  SELECT COUNT(*) > 0 FROM information_schema.TABLES
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'deposit_claims'
);
SET @has_proof := (
  SELECT COUNT(*) > 0 FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'deposit_claims'
     AND COLUMN_NAME = 'proof'
);
SET @sql := IF(!@has_claims OR @has_proof,
  'SELECT 1',
  'ALTER TABLE deposit_claims ADD COLUMN proof MEDIUMTEXT NULL AFTER reference');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
