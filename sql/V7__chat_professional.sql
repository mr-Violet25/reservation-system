-- V7: professional chat upgrades (additive).
-- Run as MySQL administrator:
--   mysql -u root -p < sql/V7__chat_professional.sql

USE sergis_resort;

-- Conversation context and routing
ALTER TABLE conversations
  ADD COLUMN locale VARCHAR(10) NOT NULL DEFAULT 'en',
  ADD COLUMN channel VARCHAR(20) NOT NULL DEFAULT 'web',
  ADD COLUMN assigned_to INT NULL,
  ADD COLUMN handoff_reason VARCHAR(200) NULL,
  ADD COLUMN priority TINYINT NOT NULL DEFAULT 0,
  ADD COLUMN last_intent VARCHAR(60) NULL,
  ADD COLUMN csat TINYINT NULL,
  ADD COLUMN closed_at TIMESTAMP NULL,
  ADD CONSTRAINT fk_conv_assigned FOREIGN KEY (assigned_to) REFERENCES users(id);

-- What the bot understood, for analytics and debugging
ALTER TABLE chat_messages
  ADD COLUMN intent VARCHAR(60) NULL,
  ADD COLUMN confidence DECIMAL(4,3) NULL,
  ADD COLUMN source_refs JSON NULL,
  ADD COLUMN metadata JSON NULL;

-- Editable FAQ / policy content
CREATE TABLE IF NOT EXISTS chat_knowledge (
  id INT AUTO_INCREMENT PRIMARY KEY,
  slug VARCHAR(80) NOT NULL UNIQUE,
  category VARCHAR(40) NOT NULL,
  question VARCHAR(200) NOT NULL,
  answer TEXT NOT NULL,
  keywords VARCHAR(400) NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  updated_by INT NULL,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- Optional CSAT comments
CREATE TABLE IF NOT EXISTS chat_feedback (
  id INT AUTO_INCREMENT PRIMARY KEY,
  conversation_id INT NOT NULL,
  score TINYINT NOT NULL,
  comment VARCHAR(500) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_feedback_conv FOREIGN KEY (conversation_id)
    REFERENCES conversations(id) ON DELETE CASCADE
);

-- Event log for analytics
CREATE TABLE IF NOT EXISTS chat_events (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  conversation_id INT NULL,
  event VARCHAR(40) NOT NULL,
  detail JSON NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_chat_events_event (event, created_at)
);

-- Settings (insert if missing)
INSERT IGNORE INTO settings (setting_key, setting_value) VALUES
  ('chat_office_hours', '08:00-20:00'),
  ('chat_sla_minutes', '10'),
  ('chat_after_hours_message', 'The front desk is closed right now. Leave a message and we will reply when we reopen at 08:00.'),
  ('chat_llm_enabled', 'false'),
  ('chat_csat_enabled', 'true');
