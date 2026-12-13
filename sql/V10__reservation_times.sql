-- Adds the scheduled arrival and departure times to every reservation.
--
-- A stay is now the instant interval
--   [check_in + check_in_time, check_out + check_out_time)
-- while pricing, reports and the calendar stay date-based: the number of nights
-- is still the difference between the two DATE columns.
--
-- New installations already get these columns from sql/V1__schema.sql. Apply
-- this file once to an existing database, as the application account:
--
--   mysql -u sergis_app -p sergis_resort < sql/V10__reservation_times.sql
--
-- It is safe to run more than once: each column is added only when missing, and
-- the backfill only runs in the execution that added the column.

USE sergis_resort;

SET @added_check_in := (
  SELECT COUNT(*) = 0 FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'reservations'
     AND COLUMN_NAME = 'check_in_time'
);
SET @sql := IF(@added_check_in,
  'ALTER TABLE reservations ADD COLUMN check_in_time TIME NOT NULL DEFAULT ''14:00:00'' AFTER check_out',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @added_check_out := (
  SELECT COUNT(*) = 0 FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'reservations'
     AND COLUMN_NAME = 'check_out_time'
);
SET @sql := IF(@added_check_out,
  'ALTER TABLE reservations ADD COLUMN check_out_time TIME NOT NULL DEFAULT ''12:00:00'' AFTER check_in_time',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Existing stays inherit the standard times the resort already advertises, in
-- preference to the column defaults, so the desk sees the same values the
-- website quotes. Only the run that added the columns performs the backfill.
SET @sql := IF(@added_check_in OR @added_check_out,
  'UPDATE reservations r
     JOIN settings s ON s.setting_key = ''check_in_time''
      SET r.check_in_time = s.setting_value
    WHERE r.check_in_time = ''14:00:00''',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql := IF(@added_check_in OR @added_check_out,
  'UPDATE reservations r
     JOIN settings s ON s.setting_key = ''check_out_time''
      SET r.check_out_time = s.setting_value
    WHERE r.check_out_time = ''12:00:00''',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
