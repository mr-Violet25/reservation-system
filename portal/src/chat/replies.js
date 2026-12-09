'use strict';

/** Build a typed text payload. */
function text(value) {
  return { type: 'text', text: String(value || '') };
}

/** Build a quick-replies payload. */
function quickReplies(messageText, options) {
  return {
    type: 'quick_replies',
    text: String(messageText || ''),
    options: (options || []).map((o) => ({
      label: o.label,
      action: o.action || 'text',
      payload: o.payload || o.text || null,
      text: o.text || null,
      meta: o.meta || null
    }))
  };
}

/** Build a room carousel payload. */
function roomCarousel(rooms) {
  return { type: 'room_carousel', rooms: rooms || [] };
}

/** Build an inline form payload. */
function form(formName, fields) {
  return { type: 'form', form: formName, fields: fields || [] };
}

/** Build a link payload. */
function link(messageText, label, href) {
  return { type: 'link', text: String(messageText || ''), label: label || 'Open', href: href || '#' };
}

/** Build a handoff notice payload. */
function handoff(messageText, eta, officeHours, ticket) {
  return { type: 'handoff', text: String(messageText || ''), eta: eta || null, officeHours: officeHours || null, ticket: ticket || null };
}

/** Build a CSAT payload. */
function csat(messageText) {
  return { type: 'csat', text: messageText || 'Was this helpful?' };
}

module.exports = {
  text,
  quickReplies,
  roomCarousel,
  form,
  link,
  handoff,
  csat
};
