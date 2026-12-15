-- V13: how many months an installment claim is spread over
USE sergis_resort;

SET @has_claims := (
  SELECT COUNT(*) > 0 FROM information_schema.TABLES
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'deposit_claims'
);
SET @has_col := (
  SELECT COUNT(*) > 0 FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'deposit_claims'
     AND COLUMN_NAME = 'installment_months'
);
SET @sql := IF(!@has_claims OR @has_col,
  'SELECT 1',
  'ALTER TABLE deposit_claims ADD COLUMN installment_months INT NULL AFTER installment_type');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;