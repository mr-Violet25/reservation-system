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

  if (/(payment|pay|cash|gcash|maya|bank transfer|card|credit|deposit)/.test(text)) {
    return {
      reply: 'We accept cash, GCash, Maya, bank transfer, and credit/debit cards. A deposit is taken when you book online; the balance can be settled at the front desk when you arrive.',
      handled: true
    };
  }

  if (/(cancel|cancellation|refund)/.test(text)) {
    return {
      reply: 'Confirmed reservations can be cancelled. If you\'ve already paid a deposit, our front desk can help with a refund. Would you like to cancel, or can I help with something else?',
      handled: true
    };
  }

  if (/(pet|dog|cat|animal)/.test(text)) {
    return {
      reply: 'Pets are welcome in our beachfront cottages by prior arrangement. There may be a small cleaning fee — please ask the front desk when you book.',
      handled: true
    };
  }

  if (/(extra|additional|more|bed|person|guest|people)/.test(text)) {
    return {
      reply: 'Each room has a maximum capacity. If you need an extra bed or are bringing more guests than the room sleeps, let us know and we\'ll check what\'s available.',
      handled: true
    };
  }

  if (/(airport|transfer|pick.?up|shuttle|taxi|transport)/.test(text)) {
    return {
      reply: 'We can arrange airport transfers and tricycle pick-up from the port. Please let us know your arrival time and flight or ferry details so we can have a driver ready.',
      handled: true
    };
  }

  if (/(room type|cottage|standard|family|villa|room 101|room 201|cottage a|cottage b|villa sergi)/.test(text)) {
    return {
      reply: 'We have Standard Rooms (₱2,500/night), Family Rooms (₱4,500/night), Beachfront Cottages (₱6,000/night), and Villa Sergi (₱12,000/night). Would you like to check availability for specific dates?',
      handled: true
    };
  }

  if (/(contact|phone|call|reach|number|address|where|locat|find)/.test(text)) {
    return {
      reply: 'You can reach the front desk at the resort during check-in hours. Our team is happy to help with anything you need before or during your stay.',
      handled: true
    };
  }

  if (/(thank|thanks|bye|goodbye|see you)/.test(text)) {
    return {
      reply: 'You\'re welcome! We look forward to hosting you at Sergi\'s Beach Resort. Have a great day!',
      handled: true
    };
  }

  if (/(book|reservation|reserve|availability|available)/.test(text)) {
    return {
      reply: 'Of course — I can take the booking right here. Tell me your dates and how many guests are staying.',
      handled: true,
      action: 'book'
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

    socket.on('message', async ({ conversationId, senderType, senderName, message, guided }) => {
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
        let aiAction = null;

        if (senderType === 'guest' && !guided) {
          // Run the AI first. Guided messages come from the booking flow, which already
          // answered in the widget, so they are stored without a second reply.
          const ai = aiReply(message);
          if (ai.handled) {
            aiAction = ai.action || null;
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
          action: aiAction,
          guided: Boolean(guided),
          needsHuman: senderType === 'guest' && !guided && !aiReplyText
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
