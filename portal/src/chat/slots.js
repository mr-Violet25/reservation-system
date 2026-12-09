'use strict';

const MONTHS = {
  jan: 1, january: 1, feb: 2, february: 2, mar: 3, march: 3, apr: 4, april: 4,
  may: 5, jun: 6, june: 6, jul: 7, july: 7, aug: 8, august: 8, sep: 9, september: 9,
  oct: 10, october: 10, nov: 11, november: 11, dec: 12, december: 12
};

function toIsoDate(date) {
  const pad = (v) => String(v).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function parseGuests(text) {
  const m = (text || '').match(/(\d+)\s*(guest|guests|person|people|adults?|pax|tao)/i);
  if (m) return Number(m[1]);
  const m2 = (text || '').match(/\bfor\s+(\d+)\b/i);
  if (m2) return Number(m2[1]);
  return null;
}

function parseNights(text) {
  const m = (text || '').match(/(\d+)\s*night(s)?/i);
  if (m) return Number(m[1]);
  return null;
}

/** Parse a check-in date from free text; supports "today", "tomorrow", "friday", "Dec 20", "2026-12-20". */
function parseCheckIn(text, base = new Date()) {
  const t = (text || '').toLowerCase();
  if (/\btoday\b/.test(t)) return toIsoDate(base);
  if (/\btomorrow\b/.test(t)) {
    const d = new Date(base); d.setDate(d.getDate() + 1); return toIsoDate(d);
  }
  // ISO date
  const iso = t.match(/\b(\d{4}-\d{2}-\d{2})\b/);
  if (iso) return iso[1];
  // Month day: "dec 20" or "december 20"
  const md = t.match(/\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\s+(\d{1,2})\b/);
  if (md) {
    const month = MONTHS[md[1].slice(0, 3)];
    const day = Number(md[2]);
    const year = base.getFullYear();
    const d = new Date(year, month - 1, day);
    if (d < base) d.setFullYear(year + 1);
    return toIsoDate(d);
  }
  // Weekday: "friday", "this friday", "next friday"
  const wd = t.match(/\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b/);
  if (wd) {
    const names = ['sunday', 'monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday'];
    const target = names.indexOf(wd[1]);
    const d = new Date(base);
    const diff = (target - d.getDay() + 7) % 7;
    const offset = diff === 0 ? 7 : diff; // next occurrence
    d.setDate(d.getDate() + offset);
    return toIsoDate(d);
  }
  return null;
}

function parseReference(text) {
  const m = (text || '').match(/SBR[-\s]?[A-Z0-9]{4,}/i);
  return m ? m[0].toUpperCase().replace(/\s+/g, '') : null;
}

function parseContact(text) {
  const email = (text || '').match(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}/i);
  if (email) return email[0];
  const phone = (text || '').match(/(?:\+?63|0)?\s?9\d{2}\s?\d{3}\s?\d{4}/);
  if (phone) return phone[0].replace(/\s+/g, '');
  return null;
}

function parseSlots(text) {
  const slots = {};
  const guests = parseGuests(text);
  if (guests) slots.guests = guests;
  const nights = parseNights(text);
  const checkIn = parseCheckIn(text);
  if (checkIn) {
    slots.checkIn = checkIn;
    if (nights) {
      const d = new Date(checkIn + 'T00:00:00');
      d.setDate(d.getDate() + nights);
      slots.checkOut = toIsoDate(d);
      slots.nights = nights;
    }
  }
  const reference = parseReference(text);
  if (reference) slots.reference = reference;
  const contact = parseContact(text);
  if (contact) slots.contact = contact;
  return slots;
}

module.exports = { parseGuests, parseNights, parseCheckIn, parseSlots, parseReference, parseContact, toIsoDate };
