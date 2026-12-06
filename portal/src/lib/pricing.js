'use strict';

/**
 * Pricing shared by the booking API, the availability list and the booking
 * lookup page, so a guest never sees one total in the form and another in the
 * confirmation.
 *
 * A stay is half-open [checkIn, checkOut): each night is priced by the most
 * specific active rate rule covering that date — a room rule beats an ALL rule,
 * and among rules of the same scope the one that starts latest wins. The
 * discounted/service-charge/tax order is: nightly total, then discount (the
 * desktop app applies it), then service charge on that, then tax on the sum.
 */

const ROUND = (value) => Math.round(value * 100) / 100;

function isoDate(date) {
  const pad = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

/**
 * DATE columns arrive from mysql2 as JS Date objects (midnight, local time), so
 * String(value).slice(0, 10) silently produces "Mon Jun 01". Everything that
 * compares or prints a stored date goes through this.
 */
function toDateOnly(value) {
  if (value instanceof Date) {
    return isoDate(value);
  }
  return String(value == null ? '' : value).slice(0, 10);
}

function parseDate(value) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(value || ''));
  if (!match) {
    return null;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(year, month - 1, day);
  if (date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return null;
  }
  return date;
}

function nightsBetween(checkIn, checkOut) {
  return Math.round((checkOut.getTime() - checkIn.getTime()) / 86_400_000);
}

async function loadCharges(pool) {
  const [rows] = await pool.query(
    "SELECT setting_key, setting_value FROM settings WHERE setting_key IN ('tax_percent','service_charge_percent')"
  );
  const values = Object.fromEntries(rows.map((row) => [row.setting_key, row.setting_value]));
  return {
    taxPercent: Number(values.tax_percent) || 0,
    serviceChargePercent: Number(values.service_charge_percent) || 0
  };
}

/** Rate rules that could apply to this room and stay. */
async function loadRateRules(pool, roomId, checkIn, checkOut) {
  const [rows] = await pool.query(
    `SELECT id, name, room_id, start_date, end_date, adjustment_percent
       FROM rate_rules
      WHERE active = TRUE
        AND start_date < ?
        AND end_date > ?
        AND (room_id IS NULL OR room_id = ?)
      ORDER BY room_id IS NULL, start_date DESC, id DESC`,
    [isoDate(checkOut), isoDate(checkIn), roomId]
  );
  return rows;
}

/**
 * Every rule that overlaps the stay, for callers that price several rooms at
 * once. `ruleForNight` already ignores rules belonging to another room, so the
 * availability list sees exactly the same price per room as the booking API.
 */
async function loadAllRateRules(pool, checkIn, checkOut) {
  const [rows] = await pool.query(
    `SELECT id, name, room_id, start_date, end_date, adjustment_percent
       FROM rate_rules
      WHERE active = TRUE
        AND start_date < ?
        AND end_date > ?
      ORDER BY room_id IS NULL, start_date DESC, id DESC`,
    [isoDate(checkOut), isoDate(checkIn)]
  );
  return rows;
}

/**
 * The rule that prices one night, or null for the room's base rate.
 *
 * Precedence is decided here rather than by the caller's ordering: a rule for
 * the specific room beats an all-rooms rule, then the latest start date wins,
 * then the most recently created. Without this, the same set of rules could
 * price a night two different ways depending on query order.
 */
function ruleForNight(rules, night, roomId) {
  const day = isoDate(night);
  const matches = rules.filter((rule) => {
    if (roomId !== undefined && roomId !== null
        && rule.room_id !== null && Number(rule.room_id) !== Number(roomId)) {
      return false;
    }
    const start = toDateOnly(rule.start_date);
    const end = toDateOnly(rule.end_date);
    return start <= day && day < end;
  });
  if (matches.length === 0) {
    return null;
  }
  matches.sort((a, b) => {
    const aSpecific = a.room_id !== null && a.room_id !== undefined ? 1 : 0;
    const bSpecific = b.room_id !== null && b.room_id !== undefined ? 1 : 0;
    if (aSpecific !== bSpecific) {
      return bSpecific - aSpecific;
    }
    const byStart = toDateOnly(b.start_date).localeCompare(toDateOnly(a.start_date));
    if (byStart !== 0) {
      return byStart;
    }
    return Number(b.id || 0) - Number(a.id || 0);
  });
  return matches[0];
}

/**
 * Prices a stay.
 *
 * @returns {{nights:number, nightlyTotal:number, serviceCharge:number,
 *            tax:number, total:number,
 *            perNight:Array<{date:string, rate:number, rule:string|null}>}}
 */
function priceStay(room, checkIn, checkOut, rules, charges) {
  const nights = nightsBetween(checkIn, checkOut);
  const baseRate = Number(room.rate_per_night);
  const perNight = [];
  let nightlyTotal = 0;

  for (let index = 0; index < nights; index += 1) {
    const night = new Date(checkIn.getFullYear(), checkIn.getMonth(), checkIn.getDate() + index);
    const rule = ruleForNight(rules, night, room.id);
    const multiplier = rule ? 1 + Number(rule.adjustment_percent) / 100 : 1;
    const rate = ROUND(baseRate * multiplier);
    nightlyTotal = ROUND(nightlyTotal + rate);
    perNight.push({ date: isoDate(night), rate, rule: rule ? rule.name : null });
  }

  const serviceCharge = ROUND(nightlyTotal * (charges.serviceChargePercent / 100));
  const tax = ROUND((nightlyTotal + serviceCharge) * (charges.taxPercent / 100));
  const total = ROUND(nightlyTotal + serviceCharge + tax);

  return { nights, nightlyTotal, serviceCharge, tax, total, perNight };
}

/** Full quote for one room and one stay, reading rules and charge settings. */
async function quoteStay(pool, room, checkIn, checkOut) {
  const [rules, charges] = await Promise.all([
    loadRateRules(pool, room.id, checkIn, checkOut),
    loadCharges(pool)
  ]);
  return { ...priceStay(room, checkIn, checkOut, rules, charges), charges };
}

module.exports = {
  isoDate,
  toDateOnly,
  parseDate,
  nightsBetween,
  loadCharges,
  loadRateRules,
  loadAllRateRules,
  ruleForNight,
  priceStay,
  quoteStay
};
