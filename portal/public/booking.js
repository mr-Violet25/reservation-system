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
const contactInput = document.getElementById('lookup-contact');
const claimForm = document.getElementById('claim-form');
const claimError = document.getElementById('claim-error');
const claimNote = document.getElementById('claim-note');
const claimButton = document.getElementById('claim-submit');
const MAX_PROOF_BYTES = 1024 * 1024;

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

function prettyTime(value) {
  const match = /^(\d{1,2}:\d{2})/.exec(String(value == null ? '' : value));
  return match ? match[1] : '';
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
  setText('card-checkin', [prettyDate(booking.checkIn), prettyTime(booking.checkInTime)]
    .filter(Boolean).join(' · '));
  setText('card-checkout', [prettyDate(booking.checkOut), prettyTime(booking.checkOutTime)]
    .filter(Boolean).join(' · '));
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

  // A pending or confirmed booking may still need its downpayment declared.
  const claimable = (booking.status === 'PENDING' || booking.status === 'CONFIRMED')
    && Number(pricing.balance) > 0;
  if (claimForm) {
    claimForm.hidden = !claimable;
    if (claimError) claimError.hidden = true;
    if (claimable) {
      const amountInput = document.getElementById('claim-amount');
      const minimum = Math.round(Number(pricing.total) * 50) / 100;
      if (amountInput && !amountInput.value) {
        amountInput.value = minimum.toFixed(2);
      }
    }
  }
  if (claimNote && claimable) {
    claimNote.hidden = true;
    claimNote.textContent = '';
  }
}

async function lookup(reference, contact) {
  clearError();
  const trimmed = String(contact == null ? '' : contact).trim();
  if (!trimmed) {
    throw new Error('Enter the email address or mobile number used to book.');
  }
  // The reference is not enough on its own: the server also checks the contact.
  const params = new URLSearchParams({ reference, contact: trimmed });
  const response = await fetch(
    `/api/reservations/lookup?${params.toString()}`,
    { headers: { Accept: 'application/json' } }
  );
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    card.hidden = true;
    throw new Error(data.error || 'We could not find that booking.');
  }
  currentContact = trimmed;
  render(data.booking);
}

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  const reference = document.getElementById('lookup-reference').value.trim();
  if (!reference) {
    showError('Enter your booking reference.');
    return;
  }
  const contact = contactInput ? contactInput.value.trim() : '';
  if (!contact) {
    showError('Enter the email address or mobile number used to book.');
    contactInput?.focus();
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
  if (!currentBooking) {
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

/* ── Downpayment claim ───────────────────────────────────────────────── */

function showClaimError(message) {
  if (!claimError) return;
  claimError.textContent = message;
  claimError.hidden = false;
}

function readAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(reader.error || new Error('Could not read that photo.'));
    reader.readAsDataURL(file);
  });
}

if (claimForm) {
  claimForm.addEventListener('submit', async (event) => {
    event.preventDefault();
    if (!currentBooking || !currentContact) return;

    if (claimError) claimError.hidden = true;
    const amountInput = document.getElementById('claim-amount');
    const methodInput = document.getElementById('claim-method');
    const referenceInput = document.getElementById('claim-reference');
    const proofInput = document.getElementById('claim-proof');
    const amount = Number(amountInput && amountInput.value);
    const method = methodInput ? methodInput.value : '';
    const reference = referenceInput ? referenceInput.value.trim() : '';
    const proofFile = proofInput && proofInput.files ? proofInput.files[0] : null;
    const total = Number((currentBooking.pricing || {}).total);
    const minimum = Math.round(total * 50) / 100;

    if (!Number.isFinite(amount) || amount <= 0) {
      showClaimError('Enter the amount you paid.');
      return;
    }
    if (amount < minimum) {
      showClaimError(`Enter at least ${money(minimum)} (50% of the total) to hold the room.`);
      return;
    }
    if (amount > total) {
      showClaimError(`The downpayment cannot be more than the total of ${money(total)}.`);
      return;
    }
    if (!reference) {
      showClaimError('Enter the GCash, Maya or bank reference number.');
      return;
    }

    let proof = null;
    if (proofFile) {
      if (proofFile.size > MAX_PROOF_BYTES) {
        showClaimError('That photo is over 1 MB. Please choose a smaller image.');
        return;
      }
      try {
        proof = await readAsDataUrl(proofFile);
      } catch (err) {
        showClaimError('That photo could not be read. Try another image.');
        return;
      }
    }

    claimButton.disabled = true;
    claimButton.textContent = 'Sending…';
    try {
      const response = await fetch(
        `/api/reservations/${encodeURIComponent(currentBooking.reference)}/deposit-claim`,
        {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
          body: JSON.stringify({ contact: currentContact, amount, method, reference, proof })
        }
      );
      const data = await response.json().catch(() => ({}));
      if (!response.ok) {
        throw new Error(data.error || 'The downpayment could not be submitted.');
      }
      claimForm.hidden = true;
      if (claimNote) {
        claimNote.textContent = 'Downpayment sent. The front desk will verify it and confirm your booking.';
        claimNote.hidden = false;
      }
    } catch (err) {
      showClaimError(err.message);
    } finally {
      claimButton.disabled = false;
      claimButton.textContent = 'Submit downpayment';
    }
  });
}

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
if (prefilledReference) {
  document.getElementById('lookup-reference').value = prefilledReference;
  // The reference alone is not enough: the guest must also enter the contact
  // they booked with before the booking can be loaded.
  contactInput?.focus();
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
  if (email && contactInput && !contactInput.value) contactInput.value = email;
  clearError();

  lookupModal.classList.add('open');
  lookupModal.setAttribute('aria-hidden', 'false');
  document.body.style.overflow = 'hidden';

  const contact = contactInput ? contactInput.value.trim() : '';
  const focusTarget = !reference
    ? document.getElementById('lookup-reference')
    : (!contact ? contactInput : document.getElementById('lookup-submit'));
  focusTarget?.focus({ preventScroll: true });

  if (reference && contact) {
    lookup(reference, contact)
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
