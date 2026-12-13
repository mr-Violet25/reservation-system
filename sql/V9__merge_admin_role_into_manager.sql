-- Migration for databases created before the manager/admin role merge.
-- New installations get the two-role enum from sql/V1__schema.sql, so this file
-- does nothing there. It is safe to run more than once. Run as an administrator
-- on existing databases:
--
--   mysql -u root -p < sql/V9__merge_admin_role_into_manager.sql

USE sergis_resort;

-- Only a database whose enum still contains ADMIN needs the change.
SET @has_admin := (
  SELECT COUNT(*) > 0 FROM information_schema.COLUMNS
   WHERE TABLE_SCHEMA = DATABASE()
     AND TABLE_NAME = 'users'
     AND COLUMN_NAME = 'role'
     AND COLUMN_TYPE LIKE '%ADMIN%'
);

-- Promote every existing administrator to manager.
SET @sql := IF(@has_admin,
  'UPDATE users SET role = ''MANAGER'' WHERE role = ''ADMIN''',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Drop the now-unused ADMIN value from the enum.
SET @sql := IF(@has_admin,
  'ALTER TABLE users MODIFY COLUMN role ENUM(''FRONT_DESK'',''MANAGER'') NOT NULL DEFAULT ''FRONT_DESK''',
  'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
