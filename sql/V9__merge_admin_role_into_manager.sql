-- Migration for databases created before the manager/admin role merge.
-- New installations get the two-role enum from sql/V1__schema.sql, so they do not
-- need this file. Run once, as an administrator, on existing databases.
USE sergis_resort;

-- Promote every existing administrator to manager.
UPDATE users SET role = 'MANAGER' WHERE role = 'ADMIN';

-- Drop the now-unused ADMIN value from the enum.
ALTER TABLE users
    MODIFY COLUMN role ENUM('FRONT_DESK','MANAGER') NOT NULL DEFAULT 'FRONT_DESK';
