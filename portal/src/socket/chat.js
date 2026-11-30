const pool = require('../db');

/**
 * Simple rule-based AI for first-line chat support.
 * Returns { reply: string|null, handled: boolean }.
 * When handled is false, the conversation needs a human.
 */
function aiReply(message) {
  const text = (message || '').toLowerCase().trim();

  const greetings = ['hi', 'hello', 'hey', 'good morning', 'good afternoon', 'good evening'];
  if (greetings.some((g) => text.startsWith(g) || text === g)) {
    return {
      reply: 'Hello! Welcome to Sergi\'s Beach Resort. I can help with check-in/check-out times, room rates, amenities, or booking a room. What would you like to know?',
      handled: true
    };
  }

  if (/(check.?in|arrival)/.test(text)) {
    return {
      reply: 'Check-in is at 14:00. If you arrive earlier, we can store your luggage until your room is ready.',
      handled: true
    };
  }

  if (/(check.?out|departure)/.test(text)) {
    return {
      reply: 'Check-out is at 12:00. Late check-out may be arranged with the front desk, subject to availability.',
      handled: true
    };
  }

  if (/(rate|price|cost|how much|nightly)/.test(text)) {
    return {
      reply: 'Our rooms range from ₱2,500 per night (Standard) to ₱12,000 per night (Villa Sergi). Would you like to check availability for specific dates?',
      handled: true
    };
  }

  if (/(wifi|internet|pool|beach|amenit|facilit|parking|restaurant|food)/.test(text)) {
    return {
      reply: 'We offer free Wi-Fi, a swimming pool, beachfront cottages, parking, and an on-site restaurant. Is there a specific amenity you\'d like to know about?',
      handled: true
    };
  }

  if (/(book|reservation|reserve|availability|available)/.test(text)) {
    return {
      reply: 'You can book a room right here on our website. Pick your dates, choose a room, and we\'ll confirm your reservation instantly.',
      handled: true
    };
  }

  return { reply: null, handled: false };
}

/**
 * Wire up Socket.io chat. Guests and staff connect to the same namespace.
 * The AI replies first; when it cannot answer, the conversation is flagged
 * needs_human so a manager can take over.
 */
module.exports = function chatSocket(io, pool) {
  io.on('connection', (socket) => {
    console.log('Socket.io client connected:', socket.id);

    socket.on('join', async ({ conversationId, guestName }) => {
      try {
        let convId = conversationId;

        if (!convId) {
          // Create a new conversation for this guest
          const [result] = await pool.query(
            `INSERT INTO conversations (guest_name, status, needs_human)
             VALUES (?, 'OPEN', FALSE)`,
            [guestName || 'Guest']
          );
          convId = result.insertId;
        }

        socket.join(String(convId));
        socket.data.conversationId = convId;

        // Send back recent message history
        const [messages] = await pool.query(
          `SELECT id, sender_type, sender_name, message, ai_handled, created_at
           FROM chat_messages
           WHERE conversation_id = ?
           ORDER BY created_at ASC
           LIMIT 100`,
          [convId]
        );

        socket.emit('joined', { conversationId: convId, messages });
        console.log('Guest joined conversation', convId);
      } catch (err) {
        console.error('join error:', err);
        socket.emit('error', { message: 'Could not join conversation.' });
      }
    });

    socket.on('message', async ({ conversationId, senderType, senderName, message }) => {
      const convId = conversationId || socket.data.conversationId;
      if (!convId || !senderType || !senderName || !message) {
        socket.emit('error', { message: 'Incomplete message.' });
        return;
      }

      let connection;
      try {
        connection = await pool.getConnection();
        await connection.beginTransaction();

        // Save the incoming message
        await connection.query(
          `INSERT INTO chat_messages
             (conversation_id, sender_type, sender_name, message, ai_handled)
           VALUES (?, ?, ?, ?, FALSE)`,
          [convId, senderType, senderName, message]
        );

        let aiReplyText = null;

        if (senderType === 'guest') {
          // Run the AI first
          const ai = aiReply(message);
          if (ai.handled) {
            await connection.query(
              `INSERT INTO chat_messages
                 (conversation_id, sender_type, sender_name, message, ai_handled)
               VALUES (?, 'ai', 'Sergi AI', ?, TRUE)`,
              [convId, ai.reply]
            );
            aiReplyText = ai.reply;
          } else {
            // AI could not answer — flag for a human
            await connection.query(
              `UPDATE conversations
                 SET status = 'WAITING_STAFF', needs_human = TRUE
               WHERE id = ?`,
              [convId]
            );
          }
        }

        await connection.commit();

        // Broadcast to everyone in the conversation room
        const broadcast = {
          conversationId: convId,
          senderType,
          senderName,
          message,
          aiReply: aiReplyText,
          needsHuman: senderType === 'guest' && !aiReplyText
        };
        io.to(String(convId)).emit('message', broadcast);

        console.log('Message in conversation', convId, 'from', senderType, ':', message.slice(0, 40));
      } catch (err) {
        console.error('message error:', err);
        if (connection) {
          await connection.rollback().catch(() => { /* ignore */ });
        }
        socket.emit('error', { message: 'Message could not be sent.' });
      } finally {
        if (connection) {
          connection.release();
        }
      }
    });

    socket.on('staff-reply', async ({ conversationId, senderName, message }) => {
      const convId = conversationId || socket.data.conversationId;
      if (!convId || !senderName || !message) {
        socket.emit('error', { message: 'Incomplete staff reply.' });
        return;
      }

      let connection;
      try {
        connection = await pool.getConnection();
        await connection.beginTransaction();

        await connection.query(
          `INSERT INTO chat_messages
             (conversation_id, sender_type, sender_name, message, ai_handled)
           VALUES (?, 'staff', ?, ?, FALSE)`,
          [convId, senderName, message]
        );

        // A staff reply resolves the waiting-for-human state
        await connection.query(
          `UPDATE conversations
             SET status = 'RESOLVED', needs_human = FALSE
           WHERE id = ?`,
          [convId]
        );

        await connection.commit();

        io.to(String(convId)).emit('message', {
          conversationId: convId,
          senderType: 'staff',
          senderName,
          message,
          aiReply: null,
          needsHuman: false
        });

        console.log('Staff replied in conversation', convId, ':', message.slice(0, 40));
      } catch (err) {
        console.error('staff-reply error:', err);
        if (connection) {
          await connection.rollback().catch(() => { /* ignore */ });
        }
        socket.emit('error', { message: 'Reply could not be sent.' });
      } finally {
        if (connection) {
          connection.release();
        }
      }
    });

    socket.on('disconnect', () => {
      console.log('Socket.io client disconnected:', socket.id);
    });
  });
};
