'use strict';

/**
 * First-pass natural-language understanding for the website chat. Pure functions,
 * no database or socket access, so it can be unit tested on its own.
 *
 * Returns { intent, confidence, locale, text }.
 */

const GREETINGS = ['hi', 'hello', 'hey', 'good morning', 'good afternoon', 'good evening', 'howdy'];

const TAGALOG_HINTS = ['po', 'opo', 'salamat', 'kumusta', 'magkano', 'may', 'wala', 'saan', 'paano', 'ano', 'kailan', 'pwede', 'gusto', 'kami', 'ako', 'sila'];

function detectLocale(text) {
  const lower = (text || '').toLowerCase();
  const words = lower.split(/\s+/);
  const tagalogHits = words.filter((w) => TAGALOG_HINTS.includes(w)).length;
  if (tagalogHits >= 2) return 'fil';
  // A few common Filipino phrases
  if (/\b(salamat po|magkano po|pwede po|may room ba|kumusta)\b/.test(lower)) return 'fil';
  return 'en';
}

const INTENT_PATTERNS = [
  // Global / conversation control
  { intent: 'human', confidence: 0.95, re: /\b(human|agent|front desk|staff|person|tao|manned)\b/ },
  { intent: 'reset', confidence: 0.9, re: /\b(start over|reset|restart|begin again)\b/ },
  { intent: 'cancel_flow', confidence: 0.9, re: /^\s*(cancel|never mind|stop|forget it|wag na)\s*$/i },
  { intent: 'menu', confidence: 0.9, re: /\b(menu|what can you do|help|options|commands)\b/ },
  { intent: 'lookup_booking', confidence: 0.9, re: /\b(my booking|my reservation|reference|SBR[-\s]?[A-Z0-9]{4,})\b/i },

  // Booking and availability
  { intent: 'check_availability', confidence: 0.85, re: /\b(available|availability|free room|vacant|libre)\b/ },
  { intent: 'book_room', confidence: 0.9, re: /\b(book|reservation|reserve|mag-book|mag book)\b/ },
  { intent: 'rates', confidence: 0.9, re: /\b(rate|rates|price|cost|how much|magkano|nightly|presyo)\b/ },
  { intent: 'room_details', confidence: 0.85, re: /\b(room type|cottage|standard|family|villa|room 101|room 201|cottage a|cottage b|villa sergi|kwarto)/ },
  { intent: 'extras', confidence: 0.85, re: /\b(extra|additional|more|bed|person|guest|people|tao)\b/ },
  { intent: 'group_event', confidence: 0.85, re: /\b(wedding|event|function|group of|pax|party of|celebration)\b/ },
  { intent: 'modify_booking', confidence: 0.85, re: /\b(move|change|modify|reschedule)\b.*\b(booking|reservation)\b/ },
  { intent: 'cancel_booking', confidence: 0.85, re: /\b(cancel|cancellation)\b.*\b(booking|reservation|SBR)\b/ },

  // Existing booking
  { intent: 'booking_status', confidence: 0.85, re: /\b(status|confirmed|pending)\b/ },
  { intent: 'payment_status', confidence: 0.85, re: /\b(balance|paid|unpaid|owe|bayad)\b/ },
  { intent: 'payment_how', confidence: 0.85, re: /\b(payment|pay|cash|gcash|maya|bank transfer|card|credit|deposit|bayad)\b/ },
  { intent: 'booking_problem', confidence: 0.85, re: /\b(wrong|problem|issue|complaint|reklamo)\b/ },

  // Getting here and around
  { intent: 'directions', confidence: 0.85, re: /\b(directions?|how to get|paano pumunta|saan|location|where|mapa)\b/ },
  { intent: 'transfer', confidence: 0.85, re: /\b(airport|transfer|pick.?up|shuttle|taxi|transport|sundo)\b/ },
  { intent: 'island_trips', confidence: 0.85, re: /\b(kalanggaman|island|tour|boat|bangka)\b/ },
  { intent: 'local_info', confidence: 0.85, re: /\b(atm|pharmacy|market|botika|tindahan|palengke)\b/ },

  // Resort information
  { intent: 'checkin_times', confidence: 0.9, re: /\b(check.?in|arrival|checkin)\b/ },
  { intent: 'checkout_times', confidence: 0.9, re: /\b(check.?out|departure|checkout)\b/ },
  { intent: 'amenities', confidence: 0.85, re: /\b(wifi|internet|pool|beach|amenit|facilit|parking|restaurant|food|wi-fi)/ },
  { intent: 'dining', confidence: 0.85, re: /\b(menu|restaurant|food|dining|breakfast|corkage)\b/ },
  { intent: 'policies', confidence: 0.85, re: /\b(policy|policies|rules|batas)\b/ },
  { intent: 'accessibility', confidence: 0.85, re: /\b(wheelchair|accessible|disability|pwd)\b/ },
  { intent: 'weather', confidence: 0.8, re: /\b(weather|rain|rainy|sunny|panahon)\b/ },
  { intent: 'contact', confidence: 0.9, re: /\b(contact|phone|call|reach|number|address|locat|find|telepono)/ },
  { intent: 'greeting', confidence: 0.9, re: new RegExp('^(' + GREETINGS.join('|') + ')\\b', 'i') },
  { intent: 'thanks', confidence: 0.9, re: /\b(thank|thanks|salamat|bye|goodbye|see you|paalam)\b/ },
  { intent: 'smalltalk', confidence: 0.6, re: /\b(how are you|kumusta ka)\b/ }
];

function classify(message) {
  const text = (message || '').toLowerCase().trim();
  const locale = detectLocale(text);

  if (!text) {
    return { intent: 'unknown', confidence: 0, locale, text };
  }

  // First-match-wins, ordered by specificity above.
  for (const entry of INTENT_PATTERNS) {
    if (entry.re.test(text)) {
      return { intent: entry.intent, confidence: entry.confidence, locale, text };
    }
  }

  return { intent: 'unknown', confidence: 0, locale, text };
}

module.exports = { classify, detectLocale };
