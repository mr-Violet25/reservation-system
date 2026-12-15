-- V12: label which installment a guest's deposit claim covers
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
     AND COLUMN_NAME = 'installment_type'
);
SET @sql := IF(!@has_claims OR @has_col,
  'SELECT 1',
  'ALTER TABLE deposit_claims ADD COLUMN installment_type VARCHAR(30) NULL AFTER reference');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;