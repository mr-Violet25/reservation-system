-- V4: internal staff chat.
--
-- V1 already declares staff_chat_messages, but databases created before that table
-- was added to V1 never received it, so the Staff chat panel fails on every refresh
-- with "Table 'sergis_resort.staff_chat_messages' doesn't exist".
--
-- Run this ONCE as a MySQL administrator (the application user only has DML rights):
--   mysql -u root -p < sql/V4__staff_chat.sql
-- It is additive and idempotent: no existing row or table is modified.

USE sergis_resort;

CREATE TABLE IF NOT EXISTS staff_chat_messages (
  id INT AUTO_INCREMENT PRIMARY KEY,
  sender_id INT NULL,
  sender_name VARCHAR(100) NOT NULL,
  sender_role VARCHAR(20) NOT NULL,
  message TEXT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_staff_chat_sender FOREIGN KEY (sender_id) REFERENCES users(id)
    ON DELETE SET NULL,
  INDEX idx_staff_chat_created (created_at)
);
