-- V2__schema.sql -- Online reservation portal and real-time chat
-- Applied after V1__schema.sql, exactly once.

-- Allow reservations created by the online portal (no staff user created them)
ALTER TABLE reservations
  MODIFY COLUMN created_by INT NULL;

-- Track where a reservation originated: front desk or online guest
ALTER TABLE reservations
  ADD COLUMN booking_source ENUM('FRONT_DESK','ONLINE') NOT NULL DEFAULT 'FRONT_DESK'
  AFTER created_at;

-- Chat conversations between a guest and resort staff
CREATE TABLE IF NOT EXISTS conversations (
  id INT AUTO_INCREMENT PRIMARY KEY,
  guest_name VARCHAR(100) NOT NULL,
  guest_email VARCHAR(100),
  guest_phone VARCHAR(30),
  status ENUM('OPEN','WAITING_STAFF','RESOLVED','CLOSED') NOT NULL DEFAULT 'OPEN',
  needs_human BOOLEAN NOT NULL DEFAULT FALSE,
  reservation_id INT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_conv_res FOREIGN KEY (reservation_id) REFERENCES reservations(id)
    ON DELETE SET NULL,
  INDEX idx_conversations_status (status),
  INDEX idx_conversations_updated (updated_at),
  INDEX idx_conversations_res (reservation_id)
);

-- Individual chat messages within a conversation
CREATE TABLE IF NOT EXISTS chat_messages (
  id INT AUTO_INCREMENT PRIMARY KEY,
  conversation_id INT NOT NULL,
  sender_type ENUM('guest','staff','ai') NOT NULL,
  sender_name VARCHAR(100) NOT NULL,
  message TEXT NOT NULL,
  ai_handled BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_chat_conv FOREIGN KEY (conversation_id) REFERENCES conversations(id)
    ON DELETE CASCADE,
  INDEX idx_chat_conv (conversation_id, created_at)
);
