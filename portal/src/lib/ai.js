'use strict';

/**
 * First-line rule-based assistant for the website chat. Kept free of database and
 * socket code so it can be unit tested on its own.
 *
 * Returns { reply: string, handled: true, action?: string } when it can answer,
 * or { reply: null, handled: false } when a human should take over.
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
      reply: 'We offer free Wi-Fi, beachfront access, free parking, an on-site restaurant, air-conditioned rooms with flat-screen TVs, and a 24-hour front desk. We do not have a swimming pool — the beach is the swimming area. Is there a specific amenity you\'d like to know about?',
      handled: true
    };
  }

  if (/(payment|pay|cash|gcash|maya|bank transfer|card|credit|deposit)/.test(text)) {
    return {
      reply: 'We accept cash, GCash, Maya, bank transfer, and credit/debit cards. No prepayment is required to book online — the balance is settled at the front desk. If you have already sent a deposit, choose the deposit option when you book and enter the reference so we can verify it.',
      handled: true
    };
  }

  if (/(cancel|cancellation|refund)/.test(text)) {
    return {
      reply: 'Confirmed reservations can be cancelled online until the cutoff shown on your booking page (24 hours before check-in by default). If you have paid a deposit, the front desk will help with the refund. Would you like to cancel, or can I help with something else?',
      handled: true
    };
  }

  if (/(pet|dog|cat|animal)/.test(text)) {
    return {
      reply: 'Pet policies vary depending on the booking platform. Please message the front desk directly before arrival if you plan to bring a pet, so we can confirm what is allowed for your booking.',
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
      reply: 'The resort does not operate airport transfers. The front desk can help you arrange a tricycle or van from Palompon town or the port — please ask before you arrive with your ferry or flight details.',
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
      reply: 'Call or message the front desk at +63 905 618 3919, or email sergisresortandhotel@gmail.com. We are in Sitio Buaya, Barangay Sabang, Palompon, Leyte — about five minutes from the town proper.',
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

module.exports = { aiReply };
