'use strict';

/**
 * Guest notifications.
 *
 * Every message is written to the `notifications` table in the SAME
 * transaction as the booking change, then delivered by a worker. A mail
 * server that is down therefore never loses a confirmation — the row simply
 * stays QUEUED and is retried.
 *
 * Email is sent over SMTP when SMTP_HOST is configured (see portal/.env).
 * Without it, messages stay queued and visible in the database, which keeps
 * the portal working on a machine with no mail account.
 */

const { isoDate } = require('./pricing');

const POLICY_VERSION = '2026-12';

function money(value) {
  return '\u20b1' + Number(value || 0).toLocaleString('en-PH', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
}

function prettyDate(iso) {
  const [year, month, day] = String(iso).slice(0, 10).split('-').map(Number);
  return new Date(year, month - 1, day).toLocaleDateString('en-PH', {
    weekday: 'short', year: 'numeric', month: 'short', day: 'numeric'
  });
}

function publicUrl() {
  return (process.env.PUBLIC_URL || 'http://localhost:3000').replace(/\/$/, '');
}

async function enqueue(connection, message) {
  await connection.query(
    `INSERT INTO notifications (channel, recipient, subject, body, related_type, related_id)
     VALUES (?, ?, ?, ?, ?, ?)`,
    [
      message.channel || 'EMAIL',
      message.recipient,
      message.subject,
      message.body,
      message.relatedType || null,
      message.relatedId || null
    ]
  );
}

/** Queues a message only when we actually have somewhere to send it. */
async function enqueueEmail(connection, email, subject, body, relatedType, relatedId) {
  if (!email) {
    return;
  }
  await enqueue(connection, {
    channel: 'EMAIL',
    recipient: email,
    subject,
    body,
    relatedType,
    relatedId
  });
}

function bookingSummaryLines(booking) {
  return [
    `Booking reference: ${booking.reference}`,
    `Room: ${booking.roomName}`,
    `Check-in:  ${prettyDate(booking.checkIn)} (from ${booking.checkInTime || '14:00'})`,
    `Check-out: ${prettyDate(booking.checkOut)} (until ${booking.checkOutTime || '12:00'})`,
    `Guests:    ${booking.numGuests}`,
    '',
    `Room total:     ${money(booking.nightlyTotal)}`,
    booking.serviceCharge > 0 ? `Service charge: ${money(booking.serviceCharge)}` : null,
    booking.tax > 0 ? `Tax:            ${money(booking.tax)}` : null,
    `Total payable:  ${money(booking.total)}`,
    'Payment is settled at the front desk on arrival.'
  ].filter((line) => line !== null);
}

function confirmationEmail(booking) {
  return {
    subject: `Booking received ${booking.reference} — Sergi's Beach Resort`,
    body: [
      `Hello ${booking.guestName},`,
      '',
      'We have received your booking request. It is not confirmed yet: the front desk',
      'confirms it once your downpayment is verified.',
      '',
      ...bookingSummaryLines(booking),
      '',
      `Downpayment required: ${money(Number(booking.total) * 0.5)} (50%) within 2 days.`,
      'Until it is verified, your booking stays pending and the room is held for you.',
      '',
      `View it, add your downpayment reference or cancel it here: ${publicUrl()}/booking.html?ref=${encodeURIComponent(booking.reference)}`,
      '',
      'Free cancellation online up to the cutoff shown on that page. After that, please call the',
      `front desk at ${process.env.RESORT_PHONE || '+63 905 618 3919'}.`,
      '',
      'Sergi\'s Beach Resort and Hotel',
      'Sitio Buaya, Barangay Sabang, Palompon, Leyte'
    ].join('\n')
  };
}

function cancellationEmail(booking, cancelledBy) {
  return {
    subject: `Booking ${booking.reference} cancelled — Sergi's Beach Resort`,
    body: [
      `Hello ${booking.guestName},`,
      '',
      `Your reservation ${booking.reference} for ${booking.roomName},`,
      `${prettyDate(booking.checkIn)} to ${prettyDate(booking.checkOut)}, has been cancelled${cancelledBy ? ` by ${cancelledBy}` : ''}.`,
      '',
      'If you paid a deposit, the front desk will contact you about the refund.',
      `To book another stay: ${publicUrl()}`,
      '',
      'We hope to welcome you another time.',
      'Sergi\'s Beach Resort and Hotel'
    ].join('\n')
  };
}

function expiryEmail(booking) {
  return {
    subject: `Booking ${booking.reference} released — Sergi's Beach Resort`,
    body: [
      `Hello ${booking.guestName},`,
      '',
      `Your online booking ${booking.reference} (${booking.roomName}, ${prettyDate(booking.checkIn)}`
        + `${booking.checkInTime ? ` from ${String(booking.checkInTime).slice(0, 5)}` : ''})`,
      'was released because no deposit reached us within the hold period.',
      '',
      'You can book again here: ' + publicUrl(),
      `Or call the front desk: ${process.env.RESORT_PHONE || '+63 905 618 3919'}.`,
      '',
      'Sergi\'s Beach Resort and Hotel'
    ].join('\n')
  };
}

/** Creates the SMTP transport when configured, otherwise null. */
function createMailer() {
  const host = process.env.SMTP_HOST;
  if (!host) {
    return null;
  }
  let nodemailer;
  try {
    nodemailer = require('nodemailer');
  } catch (err) {
    console.warn('SMTP_HOST is set but nodemailer is not installed; notifications stay queued.');
    return null;
  }
  const port = Number(process.env.SMTP_PORT) || 587;
  const transport = nodemailer.createTransport({
    host,
    port,
    secure: port === 465,
    auth: process.env.SMTP_USER
      ? { user: process.env.SMTP_USER, pass: process.env.SMTP_PASS || '' }
      : undefined
  });
  return {
    from: process.env.MAIL_FROM || 'Sergi\'s Beach Resort <no-reply@sergisresort.local>',
    send: (message) => transport.sendMail({
      from: process.env.MAIL_FROM || 'Sergi\'s Beach Resort <no-reply@sergisresort.local>',
      to: message.recipient,
      subject: message.subject,
      text: message.body
    })
  };
}

const MAX_ATTEMPTS = 5;

/**
 * Sends a batch of queued notifications. Returns {sent, failed, skipped}.
 * A message that has failed MAX_ATTEMPTS times is marked FAILED and left for
 * a human; it is never silently dropped.
 */
async function sendPending(pool, mailer, limit = 20) {
  if (!mailer) {
    return { sent: 0, failed: 0, skipped: 0 };
  }
  const [rows] = await pool.query(
    `SELECT id, recipient, subject, body, attempts
       FROM notifications
      WHERE status = 'QUEUED' AND channel = 'EMAIL'
      ORDER BY id
      LIMIT ?`,
    [limit]
  );

  let sent = 0;
  let failed = 0;
  for (const row of rows) {
    try {
      await mailer.send(row);
      await pool.query(
        "UPDATE notifications SET status = 'SENT', sent_at = CURRENT_TIMESTAMP, attempts = attempts + 1, last_error = NULL WHERE id = ?",
        [row.id]
      );
      sent += 1;
    } catch (err) {
      const attempts = row.attempts + 1;
      await pool.query(
        `UPDATE notifications
            SET attempts = ?, last_error = ?,
                status = IF(? >= ?, 'FAILED', 'QUEUED')
          WHERE id = ?`,
        [attempts, String(err.message || err).slice(0, 300), attempts, MAX_ATTEMPTS, row.id]
      );
      failed += 1;
    }
  }
  return { sent, failed, skipped: 0 };
}

/** Runs the outbox worker; a no-op when SMTP is not configured. */
function startNotificationWorker(pool, mailer, intervalMs = 60_000) {
  if (!mailer) {
    console.log('Email not configured (SMTP_HOST unset): guest notifications stay queued in MySQL.');
    return null;
  }
  const run = async () => {
    try {
      const result = await sendPending(pool, mailer);
      if (result.sent || result.failed) {
        console.log(`Notifications: ${result.sent} sent, ${result.failed} failed`);
      }
    } catch (err) {
      console.error('Notification worker failed:', err.message);
    }
  };
  run();
  const timer = setInterval(run, intervalMs);
  timer.unref();
  return timer;
}

module.exports = {
  POLICY_VERSION,
  money,
  prettyDate,
  enqueue,
  enqueueEmail,
  confirmationEmail,
  cancellationEmail,
  expiryEmail,
  bookingSummaryLines,
  createMailer,
  sendPending,
  startNotificationWorker
};
