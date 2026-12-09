'use strict';

/**
 * Guest self-service: look up, print and cancel a booking with its reference
 * plus the email or phone used to book. All checks (including the cancellation
 * cutoff) happen on the server; this page only presents the result.
 */

const form = document.getElementById('lookup-form');
const errorEl = document.getElementById('lookup-error');
const card = document.getElementById('booking-card');
const cancelButton = document.getElementById('cancel-booking');
const lookupModal = document.getElementById('booking-lookup-modal');

let currentBooking = null;
let currentContact = '';
let lookupTrigger = null;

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

function setText(id, value) {
  const el = document.getElementById(id);
  if (el) {
    el.textContent = value;
  }
}

function showError(message) {
  errorEl.textContent = message;
  errorEl.hidden = false;
}

function clearError() {
  errorEl.textContent = '';
  errorEl.hidden = true;
}

function render(booking) {
  currentBooking = booking;
  card.hidden = false;

  setText('card-reference', booking.reference);
  setText('card-room', booking.roomName);
  setText('card-guest', booking.guestName);
  setText('card-checkin', prettyDate(booking.checkIn));
  setText('card-checkout', prettyDate(booking.checkOut));
  setText('card-guests', `${booking.numGuests} guest${booking.numGuests === 1 ? '' : 's'}`);
  setText('card-contact', [booking.guestEmail, booking.guestPhone].filter(Boolean).join(' · '));

  const statusEl = document.getElementById('card-status');
  statusEl.textContent = booking.status.replace('_', ' ').toLowerCase();
  statusEl.dataset.status = booking.status;

  const pricing = booking.pricing || {};
  setText('card-nightly', money(pricing.nightlyTotal));
  setText('card-total', money(pricing.total));
  setText('card-paid', money(pricing.paid));
  setText('card-balance', money(pricing.balance));

  const serviceRow = document.getElementById('card-service-row');
  const taxRow = document.getElementById('card-tax-row');
  serviceRow.hidden = !(Number(pricing.serviceCharge) > 0);
  taxRow.hidden = !(Number(pricing.tax) > 0);
  setText('card-service', money(pricing.serviceCharge));
  setText('card-tax', money(pricing.tax));

  const noteEl = document.getElementById('card-note');
  if (booking.notes) {
    noteEl.textContent = `Special requests: ${booking.notes}`;
    noteEl.hidden = false;
  } else {
    noteEl.hidden = true;
  }

  if (booking.canCancel) {
    cancelButton.hidden = false;
    const cutoff = booking.cancelCutoff ? new Date(booking.cancelCutoff) : null;
    setText('cancel-policy', cutoff
      ? `Free cancellation online until ${cutoff.toLocaleString('en-PH')}.`
      : 'Free cancellation online before the cutoff.');
  } else {
    cancelButton.hidden = true;
    setText('cancel-policy', booking.cancelReason || '');
  }
}

async function lookup(reference, contact) {
  clearError();
  const response = await fetch(
    `/api/reservations/lookup?reference=${encodeURIComponent(reference)}&contact=${encodeURIComponent(contact)}`,
    { headers: { Accept: 'application/json' } }
  );
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    card.hidden = true;
    throw new Error(data.error || 'We could not find that booking.');
  }
  currentContact = contact;
  render(data.booking);
}

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  const reference = document.getElementById('lookup-reference').value.trim();
  const contact = document.getElementById('lookup-contact').value.trim();
  if (!reference || !contact) {
    showError('Enter both your booking reference and the email or mobile number you booked with.');
    return;
  }

  const button = document.getElementById('lookup-submit');
  button.disabled = true;
  const label = button.textContent;
  button.textContent = 'Looking up…';
  try {
    await lookup(reference, contact);
  } catch (err) {
    showError(err.message);
  } finally {
    button.disabled = false;
    button.textContent = label;
  }
});

cancelButton.addEventListener('click', async () => {
  if (!currentBooking || !currentContact) {
    return;
  }
  const confirmed = window.confirm(
    `Cancel booking ${currentBooking.reference}?\n\n` +
    'This releases the room. If you paid a deposit, the front desk will contact you about the refund.'
  );
  if (!confirmed) {
    return;
  }

  cancelButton.disabled = true;
  cancelButton.textContent = 'Cancelling…';
  try {
    const response = await fetch(
      `/api/reservations/${encodeURIComponent(currentBooking.reference)}/cancel`,
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        body: JSON.stringify({ contact: currentContact })
      }
    );
    const data = await response.json().catch(() => ({}));
    if (!response.ok) {
      throw new Error(data.error || 'The booking could not be cancelled.');
    }
    clearError();
    render(data.booking);
    setText('card-note', 'Your booking was cancelled. A confirmation was sent to your email.');
    document.getElementById('card-note').hidden = false;
  } catch (err) {
    showError(err.message);
  } finally {
    cancelButton.disabled = false;
    cancelButton.textContent = 'Cancel booking';
  }
});

document.getElementById('print-booking').addEventListener('click', printBooking);

/**
 * Prints just the confirmation. On the main site the lookup lives in a modal,
 * so printing needs to hide the rest of the page (see booking.css).
 */
function printBooking() {
  if (!currentBooking) {
    showError('Find your booking first, then print it.');
    return;
  }

  if (!lookupModal) {
    window.print();
    return;
  }

  document.body.classList.add('is-printing-booking');
  const cleanup = () => {
    document.body.classList.remove('is-printing-booking');
    window.removeEventListener('afterprint', cleanup);
  };
  window.addEventListener('afterprint', cleanup);
  window.print();
  // Safety net for browsers that print asynchronously or skip afterprint.
  setTimeout(cleanup, 4000);
}

// A link from the booking confirmation arrives with the code (and usually the
// email) prefilled, so the page can look up immediately.
const params = new URLSearchParams(window.location.search);
const prefilledReference = params.get('ref');
const prefilledEmail = params.get('email');
if (prefilledReference) {
  document.getElementById('lookup-reference').value = prefilledReference;
}
if (prefilledEmail) {
  document.getElementById('lookup-contact').value = prefilledEmail;
}
if (prefilledReference && prefilledEmail) {
  // One lookup serves both the prefilled view and the print link; calling it
  // twice raced the two renders and spent the rate limit twice.
  lookup(prefilledReference, prefilledEmail)
    .then(() => {
      if (params.get('print') === '1') {
        window.print();
      }
    })
    .catch((err) => showError(err.message));
}

/* ── Modal presentation on the main site ────────────────────────────── */

function isModalOpen(id) {
  return document.getElementById(id)?.classList.contains('open') === true;
}

function openLookupModal(trigger) {
  if (!lookupModal) return;

  // A mobile menu may be open behind the dialog.
  document.getElementById('nav-list')?.classList.remove('active');
  document.getElementById('main-nav')?.classList.remove('open');
  document.getElementById('site-header')?.classList.remove('nav-open');
  document.getElementById('nav-toggle')?.setAttribute('aria-expanded', 'false');

  const reference = trigger?.dataset.bookingRef || '';
  const email = trigger?.dataset.bookingEmail || '';

  if (reference) document.getElementById('lookup-reference').value = reference;
  if (email) document.getElementById('lookup-contact').value = email;
  clearError();

  lookupModal.classList.add('open');
  lookupModal.setAttribute('aria-hidden', 'false');
  document.body.style.overflow = 'hidden';

  const focusTarget = !reference
    ? document.getElementById('lookup-reference')
    : !email
      ? document.getElementById('lookup-contact')
      : document.getElementById('lookup-submit');
  focusTarget?.focus({ preventScroll: true });

  if (reference && email) {
    lookup(reference, email)
      .then(() => {
        if (trigger?.hasAttribute('data-booking-lookup-print')) printBooking();
      })
      .catch((err) => showError(err.message));
  }
}

function closeLookupModal() {
  if (!lookupModal || !lookupModal.classList.contains('open')) return;

  lookupModal.classList.remove('open');
  lookupModal.setAttribute('aria-hidden', 'true');
  if (!isModalOpen('booking-modal') && !isModalOpen('availability-modal') && !isModalOpen('deposit-modal')) {
    document.body.style.overflow = '';
  }
  if (lookupTrigger) {
    if (lookupTrigger.offsetParent !== null) lookupTrigger.focus({ preventScroll: true });
    lookupTrigger = null;
  }
}

if (lookupModal) {
  document.querySelectorAll('[data-booking-lookup-open]').forEach((trigger) => {
    trigger.addEventListener('click', (event) => {
      event.preventDefault();
      lookupTrigger = trigger;
      openLookupModal(trigger);
    });
  });

  lookupModal.querySelectorAll('[data-booking-lookup-close]').forEach((el) => {
    el.addEventListener('click', closeLookupModal);
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && lookupModal.classList.contains('open')) {
      // Close only the topmost dialog; other modals may be open behind it.
      event.stopPropagation();
      closeLookupModal();
    }
  }, true);

  // Keep focus inside the dialog while it is open.
  lookupModal.addEventListener('keydown', (event) => {
    if (event.key !== 'Tab') return;
    const focusables = Array.from(lookupModal.querySelectorAll('button, input, select, a[href]'))
      .filter((el) => !el.disabled && el.tabIndex >= 0 && el.offsetParent !== null);
    if (!focusables.length) return;
    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  });
}
