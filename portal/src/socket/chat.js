'use strict';

const pool = require('../db');
const dialogue = require('../chat/dialogue');
const {
  newToken,
  tokenMatches,
  cleanName,
  cleanMessage,
  cleanClientId
} = require('../lib/chatSecurity');
const { RateLimiter } = require('../lib/rateLimiter');

const UNAVAILABLE = 'Live chat is temporarily unavailable. Please call the front desk at +63 905 618 3919.';
const HISTORY_LIMIT = 100;
const MESSAGES_PER_MINUTE = 12;
const JOINS_PER_MINUTE = 10;

/**
 * The security columns live in sql/V1__schema.sql (single schema file). Until that
 * migration is applied the chat is switched off (it must never fall back to
 * unauthenticated reads), with one clear log line naming the missing script.
 */
let schemaReady = null;
function chatSchemaReady() {
  if (schemaReady !== null) {
    return schemaReady;
  }
  // Both the security columns (V1) and the assistant columns (V7) are required:
  // checking only the token columns used to let the chat switch on and then fail
  // on every message with an unknown-column error.
  const REQUIRED_COLUMNS = [
    'conversations.access_token',
    'conversations.last_intent',
    'conversations.handoff_reason',
    'conversations.priority',
    'chat_messages.client_message_id',
    'chat_messages.intent',
    'chat_messages.confidence',
    'chat_messages.metadata'
  ];
  schemaReady = pool
    .query(
      `SELECT TABLE_NAME, COLUMN_NAME
         FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME IN ('conversations', 'chat_messages')`
    )
    .then(([rows]) => {
      const columns = new Set(rows.map((row) => `${row.TABLE_NAME}.${row.COLUMN_NAME}`));
      const missing = REQUIRED_COLUMNS.filter((column) => !columns.has(column));
      if (missing.length > 0) {
        console.error(
          'Chat is disabled: the database is missing ' + missing.join(', ')
          + '. Apply sql/V1__schema.sql and sql/V7__chat_professional.sql to the '
          + 'sergis_resort database, then restart the portal.'
        );
      }
      return missing.length === 0;
    })
    .catch((err) => {
      console.error('Could not check the chat schema:', err.message);
      return false;
    });
  return schemaReady;
}

/** Creates a conversation owned by a fresh access token. */
async function createConversation(guestName) {
  const token = newToken();
  const [result] = await pool.query(
    `INSERT INTO conversations (guest_name, status, needs_human, access_token)
     VALUES (?, 'OPEN', FALSE, ?)`,
    [guestName, token]
  );
  return { id: result.insertId, token };
}

/**
 * Resolves an existing conversation from the browser's stored id + token.
 * Returns null when the token does not match, so a guessed id cannot be read.
 */
async function findConversation(conversationId, token) {
  if (!Number.isInteger(conversationId) || conversationId <= 0 || !token) {
    return null;
  }
  const [rows] = await pool.query(
    'SELECT id, access_token FROM conversations WHERE id = ?',
    [conversationId]
  );
  if (rows.length === 0 || !tokenMatches(rows[0].access_token, token)) {
    return null;
  }
  return { id: rows[0].id, token: rows[0].access_token };
}

/**
 * The desktop app writes staff replies straight to MySQL, so it has no socket to
 * notify this server. Poll for new staff messages and push them into the guest's
 * room. This starts after the current high-water mark, so old replies are not
 * replayed; the join handler already sends those as history.
 */
function startStaffReplyPump(io, connectionPool) {
  let lastId = 0;

  const initialise = async () => {
    const [rows] = await connectionPool.query(
      "SELECT COALESCE(MAX(id), 0) AS id FROM chat_messages WHERE sender_type = 'staff'"
    );
    lastId = rows[0].id;
  };

  const pump = async () => {
    const [rows] = await connectionPool.query(
      `SELECT id, conversation_id, sender_name, message
         FROM chat_messages
        WHERE sender_type = 'staff' AND id > ?
        ORDER BY id ASC LIMIT 50`,
      [lastId]
    );
    for (const row of rows) {
      io.to(String(row.conversation_id)).emit('staff-reply', {
        conversationId: row.conversation_id,
        messageId: row.id,
        senderName: row.sender_name,
        message: row.message
      });
      lastId = row.id;
    }
  };

  // A database that is not ready at boot must not disable staff replies for the
  // life of the process: retry the watermark until it succeeds, then poll.
  const startPolling = () => {
    initialise()
      .then(() => {
        setInterval(() => {
          pump().catch((err) => console.error('Staff reply pump failed:', err.message));
        }, 3000);
      })
      .catch((err) => {
        console.error('Could not start staff reply pump, retrying in 30s:', err.message);
        const retry = setTimeout(startPolling, 30_000);
        if (typeof retry.unref === 'function') retry.unref();
      });
  };
  startPolling();
}

/**
 * Wire up Socket.io chat. Every website socket is a guest: the client never
 * chooses its own sender type or name, so a browser cannot post as staff or as
 * the AI. Staff reply from the desktop app, which writes to MySQL directly.
 */
module.exports = function chatSocket(io, connectionPool = pool) {
  startStaffReplyPump(io, connectionPool);

  io.on('connection', (socket) => {
    console.log('Socket.io client connected:', socket.id);

    socket.data.rate = new RateLimiter(MESSAGES_PER_MINUTE, 60_000);
    socket.data.joinRate = new RateLimiter(JOINS_PER_MINUTE, 60_000);

    socket.on('join', async (payload = {}) => {
      try {
        if (!(await chatSchemaReady())) {
          socket.emit('error', { message: UNAVAILABLE });
          return;
        }
        if (!socket.data.joinRate.allow()) {
          socket.emit('error', { message: 'Please wait a moment before opening the chat again.' });
          return;
        }

        const requestedId = Number(payload.conversationId);
        const conversation = await findConversation(
          Number.isInteger(requestedId) ? requestedId : 0,
          typeof payload.token === 'string' ? payload.token : ''
        ) || await createConversation(cleanName(payload.guestName));

        socket.join(String(conversation.id));
        socket.data.conversationId = conversation.id;
        socket.data.guestName = cleanName(payload.guestName);

        const [messages] = await connectionPool.query(
          `SELECT id, sender_type, sender_name, message, ai_handled, intent, confidence, metadata, created_at
             FROM chat_messages
            WHERE conversation_id = ?
            ORDER BY created_at ASC, id ASC
            LIMIT ?`,
          [conversation.id, HISTORY_LIMIT]
        );

        socket.emit('joined', {
          conversationId: conversation.id,
          token: conversation.token,
          messages
        });
        console.log('Guest joined conversation', conversation.id);
      } catch (err) {
        console.error('join error:', err);
        socket.emit('error', { message: UNAVAILABLE });
      }
    });

    socket.on('message', async (payload = {}) => {
      const conversationId = socket.data.conversationId;
      if (!conversationId) {
        socket.emit('error', { message: 'Open the chat before sending a message.' });
        return;
      }
      if (!socket.data.rate.allow()) {
        socket.emit('error', { message: 'You are sending messages too quickly. Please wait a moment.' });
        return;
      }

      const text = cleanMessage(payload.message);
      if (!text) {
        socket.emit('error', { message: 'Type a message before sending.' });
        return;
      }

      // The identity is the one captured at join; anything the browser claims is ignored.
      const senderType = 'guest';
      const senderName = socket.data.guestName || 'Guest';
      const clientId = cleanClientId(payload.clientId);
      const guided = payload.guided === true;

      let connection;
      let assistant = null;
      try {
        // Run the assistant before opening the transaction. It uses its own pooled
        // connection (and may call an LLM), so doing that while holding the
        // conversation row lock made concurrent messages wait for the lock and time
        // out under a burst. Guided messages already answered inside the widget.
        if (!guided) {
          assistant = await dialogue.processMessage({
            conversationId, message: text, pool: connectionPool
          });
        }
        connection = await connectionPool.getConnection();
        await connection.beginTransaction();

        // Lock the conversation row before inserting anything. Each insert takes a
        // shared lock on this row through the foreign key, so two messages that
        // also updated it afterwards deadlocked. Taking the row first makes
        // messages in one conversation run one at a time, in arrival order, and
        // it is also the column the desktop app polls for new activity.
        await connection.query(
          'UPDATE conversations SET updated_at = NOW() WHERE id = ?',
          [conversationId]
        );

        // A reconnect may resend the same message: clientId makes it idempotent.
        if (clientId) {
          const [seen] = await connection.query(
            `SELECT id FROM chat_messages
              WHERE conversation_id = ? AND client_message_id = ? LIMIT 1`,
            [conversationId, clientId]
          );
          if (seen.length > 0) {
            await connection.rollback();
            return;
          }
        }

        const [inserted] = await connection.query(
          `INSERT INTO chat_messages
             (conversation_id, sender_type, sender_name, message, client_message_id, ai_handled)
           VALUES (?, ?, ?, ?, ?, FALSE)`,
          [conversationId, senderType, senderName, text, clientId]
        );

        let aiReplyText = null;
        let aiMessage = null;
        const aiIntent = assistant ? (assistant.intent || null) : null;
        const aiConfidence = assistant && typeof assistant.confidence === 'number'
          ? assistant.confidence : null;
        const aiAction = assistant ? (assistant.action || null) : null;
        const aiMessages = assistant && Array.isArray(assistant.messages)
          ? assistant.messages : null;
        const aiSlots = assistant ? (assistant.slots || null) : null;
        const aiBooking = assistant ? (assistant.booking || null) : null;
        const aiContact = assistant ? (assistant.contact || null) : null;
        const aiPriority = assistant && typeof assistant.priority === 'number'
          ? assistant.priority : 0;
        const needsHuman = assistant ? assistant.needsHuman === true : false;
        const handoffReason = assistant ? (assistant.handoffReason || null) : null;

        if (assistant) {
          const renderedText = (aiMessages || [])
            .map((m) => (m && (m.text || m.message)) || '')
            .filter(Boolean)
            .join('\n');
          const replyText = assistant.reply || renderedText || null;

          if (replyText) {
            const [aiInsert] = await connection.query(
              `INSERT INTO chat_messages
                 (conversation_id, sender_type, sender_name, message, ai_handled,
                  intent, confidence, metadata)
               VALUES (?, 'ai', 'Sergi AI', ?, TRUE, ?, ?, ?)`,
              [conversationId, replyText, aiIntent, aiConfidence,
                aiMessages ? JSON.stringify(aiMessages) : null]
            );
            aiReplyText = replyText;
            aiMessage = { id: aiInsert.insertId, message: replyText };
          }

          if (needsHuman) {
            await connection.query(
              `UPDATE conversations
                  SET status = 'WAITING_STAFF', needs_human = TRUE,
                      last_intent = ?, handoff_reason = ?, priority = ?,
                      guest_name = COALESCE(?, guest_name),
                      guest_phone = COALESCE(?, guest_phone),
                      guest_email = COALESCE(?, guest_email)
                WHERE id = ?`,
              [aiIntent, handoffReason, aiPriority,
                aiContact && aiContact.name ? aiContact.name : null,
                aiContact && aiContact.phone ? aiContact.phone : null,
                aiContact && aiContact.email ? aiContact.email : null,
                conversationId]
            );
            try {
              await connection.query(
                `INSERT INTO audit_log (user_id, username, action, entity, entity_id, details)
                 VALUES (NULL, 'CHATBOT', 'CHAT_HANDOFF', 'CONVERSATION', ?, ?)`,
                [conversationId, `Handoff: ${handoffReason || 'unknown'}, intent ${aiIntent || 'n/a'}`]
              );
            } catch (auditErr) {
              // audit_log must never block a chat reply
            }
          } else if (aiIntent) {
            await connection.query(
              'UPDATE conversations SET last_intent = ? WHERE id = ?',
              [aiIntent, conversationId]
            );
          }
        }

        await connection.commit();

                io.to(String(conversationId)).emit('message', {
          conversationId,
          messageId: inserted.insertId,
          clientId,
          senderType,
          senderName,
          message: text,
          aiReply: aiReplyText,
          aiMessage,
          aiMessages,
          intent: aiIntent,
          confidence: aiConfidence,
          action: aiAction,
          slots: aiSlots,
          booking: aiBooking,
          guided,
          needsHuman
        });

        console.log('Message in conversation', conversationId, 'from', senderType, ':', text.slice(0, 40));
      } catch (err) {
        if (connection) {
          await connection.rollback().catch(() => { /* ignore */ });
        }
        // Two tabs sent the same clientId at once and the unique key rejected the copy.
        if (err.code === 'ER_DUP_ENTRY') {
          return;
        }
        console.error('message error:', err);
        socket.emit('error', { message: 'Message could not be sent.' });
      } finally {
        if (connection) {
          connection.release();
        }
      }
    });

    socket.on('link-booking', async (payload = {}) => {
      const conversationId = socket.data.conversationId;
      if (!conversationId) return;
      const reservationId = Number(payload.reservationId);
      const name = (payload.guestName || '').toString().trim().slice(0, 100) || null;
      const phone = (payload.guestPhone || '').toString().trim().slice(0, 30) || null;
      const email = (payload.guestEmail || '').toString().trim().slice(0, 100) || null;
      try {
        await connectionPool.query(
          `UPDATE conversations
              SET reservation_id = COALESCE(?, reservation_id),
                  guest_name = COALESCE(?, guest_name),
                  guest_phone = COALESCE(?, guest_phone),
                  guest_email = COALESCE(?, guest_email)
            WHERE id = ?`,
          [Number.isInteger(reservationId) && reservationId > 0 ? reservationId : null,
            name, phone, email, conversationId]
        );
      } catch (err) {
        console.error('link-booking error:', err.message);
      }
    });

    socket.on('disconnect', () => {
      console.log('Socket.io client disconnected:', socket.id);
    });
  });
};
