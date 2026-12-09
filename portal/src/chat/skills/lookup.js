'use strict';

const reservations = require('../../routes/reservations');

async function lookupBooking(reference, contact) {
  if (!reference || !contact) {
    return { error: 'Enter your booking reference and the email or phone you used.' };
  }
  try {
    const row = await reservations.findBooking(reference, contact);
    if (!row) {
      return { error: 'We could not find a booking with that reference and contact detail.' };
    }
    const hours = await reservations.cancelWindowHours();
    const booking = reservations.bookingView(row, hours);
    return { booking };
  } catch (err) {
    return { error: 'Could not look up your booking right now. Please try again.' };
  }
}

module.exports = { lookupBooking };