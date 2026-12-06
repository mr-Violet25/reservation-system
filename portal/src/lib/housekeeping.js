'use strict';

/**
 * Housekeeping readiness decides whether a room can be sold right now. A room
 * that is dirty has not been turned over since the last guest, and an
 * out-of-order room cannot host anyone, so both stay off the booking page.
 * Rooms with no housekeeping row have never been flagged and read as clean.
 */
const SELLABLE_STATUSES = ['CLEAN', 'INSPECTED'];

function isSellable(status) {
  if (status == null) {
    return true;
  }
  return SELLABLE_STATUSES.includes(String(status).toUpperCase());
}

function unavailableMessage(roomName, status) {
  if (String(status).toUpperCase() === 'OUT_OF_ORDER') {
    return `${roomName} is out of order and cannot be booked online. Please call the front desk.`;
  }
  return `${roomName} is not ready for guests yet. Please call the front desk.`;
}

module.exports = { SELLABLE_STATUSES, isSellable, unavailableMessage };
