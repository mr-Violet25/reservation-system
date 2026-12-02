-- V4__chat_security.sql -- Website chat access control and message idempotency
-- Applied after V3__cms.sql, exactly once.

-- Every website conversation gets an unguessable access token. The portal returns it
-- to the browser that created the conversation and requires it to rejoin, so knowing
-- (or guessing) a conversation id is not enough to read someone else's messages.
ALTER TABLE conversations
  ADD COLUMN access_token CHAR(48) NULL AFTER reservation_id;

-- The browser sends one client id per message. On a reconnect it can resend the same
-- message and the unique key makes the server ignore the second copy instead of
-- storing and broadcasting a duplicate. NULL is allowed so existing rows stay valid.
ALTER TABLE chat_messages
  ADD COLUMN client_message_id VARCHAR(64) NULL AFTER message,
  ADD UNIQUE KEY uq_chat_client_message (conversation_id, client_message_id);
