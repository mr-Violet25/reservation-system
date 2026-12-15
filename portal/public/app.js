/* ==========================================================================
   Sergi's Beach Resort — Portal Frontend JS
   Professional booking experience, gallery, navigation, and interactions
   ========================================================================== */

const API_BASE = ''; // same origin

document.documentElement.classList.add('js');

/* ------------------------------------------------------------------ */
const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
if (prefersReduced) document.body.classList.add('reduced-motion');

/* ── Data (customer-facing room information) ─────────────────────────────── */

/** Live room records from the shared DB, including the website listing fields. */
let roomsFromApi = [];

/** House arrival/departure times; the guest may change them in the forms. */
const standardTimes = { checkInTime: '14:00', checkOutTime: '12:00' };

/** Page copy and gallery tiles maintained in the desktop app's Website tab. */
let siteContent = {};
let siteGallery = [];
let siteLoaded = false;

/** The gallery grid shows at most nine photos (three rows of three). */
const GALLERY_LIMIT = 9;

/** A receipt photo must be no larger than 1 MB. */
const MAX_PROOF_BYTES = 1024 * 1024;

/** Reads a File into a base64 data URL. */
function readAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(reader.error || new Error('Could not read that photo.'));
    reader.readAsDataURL(file);
  });
}

/** Fetch the editable page copy and gallery from the shared DB. */
async function fetchSite() {
  try {
    const res = await fetch(`${API_BASE}/api/site`, {
      headers: { 'Accept': 'application/json' }
    });
    if (!res.ok) throw new Error('Unable to load website content.');
    const data = await res.json();
    siteContent = data.content || {};
    siteGallery = Array.isArray(data.gallery) ? data.gallery : [];
  } catch (err) {
    console.error('Failed to load website content:', err);
    siteContent = {};
    siteGallery = [];
  } finally {
    siteLoaded = true;
  }
}

/** Fetch live rooms from the shared MySQL DB via the Express API. */
async function fetchRooms() {
  try {
    const res = await fetch(`${API_BASE}/api/rooms`, {
      headers: { 'Accept': 'application/json' }
    });
    if (!res.ok) throw new Error('Unable to load rooms.');
    const data = await res.json();
    roomsFromApi = data.rooms || [];
    if (normalizeClockInput(data.checkInTime)) standardTimes.checkInTime = normalizeClockInput(data.checkInTime);
    if (normalizeClockInput(data.checkOutTime)) standardTimes.checkOutTime = normalizeClockInput(data.checkOutTime);
  } catch (err) {
    console.error('Failed to load rooms from API:', err);
    roomsFromApi = [];
  }
}

/** Room records enriched with the display fields an admin maintains in the desktop app. */
function mergeRooms() {
  return roomsFromApi.map(room => ({
    id: room.id,
    name: room.name,
    type: room.type,
    capacity: room.capacity,
    rate_per_night: room.rate_per_night,
    rateDisplay: formatMoney(room.rate_per_night) + ' / night',
    capacityDisplay: `Up to ${room.capacity} Guests`,
    tag: room.display_tag || room.type || 'Room',
    beds: room.beds || '',
    highlights: room.highlights || '',
    amenities: String(room.amenities || '')
      .split(',')
      .map(item => item.trim())
      .filter(Boolean),
    imagePath: room.image_path || '',
    sortOrder: room.sort_order == null ? 999 : Number(room.sort_order),
  })).sort((a, b) => a.sortOrder - b.sortOrder || a.name.localeCompare(b.name));
}

/** The CMS value for a key, or an empty string when it is not set. */
function siteValue(key) {
  const value = siteContent[key];
  return typeof value === 'string' && value.trim() ? value : '';
}

/** Escaped text where *asterisks* become italics, used by headings edited in the CMS. */
function renderInline(value) {
  return escapeHtml(value).replace(/\*([^*]+)\*/g, '<em>$1</em>');
}

/** Absolute URL for an uploaded photo path, or an empty string when there is none. */
function roomImageUrl(imagePath) {
  if (!imagePath) return '';
  return imagePath.startsWith('/') ? imagePath : '/' + imagePath;
}

/** Uploaded photo when there is one; otherwise the site's hatched placeholder. */
function mediaBlock({ imagePath, alt, tag, modifier = '', extra = '' }) {
  const url = roomImageUrl(imagePath);
  if (url) {
    return `<div class="media ${modifier} media--photo">
      <img class="media__img" src="${escapeHtml(url)}" alt="${escapeHtml(alt)}" loading="lazy" decoding="async" />
      ${tag ? `<span class="media__tag media__tag--photo">${escapeHtml(tag)}</span>` : ''}
      ${extra}
    </div>`;
  }
  return `<div class="media ${modifier}" role="img" aria-label="Photo placeholder: ${escapeHtml(alt)}">
    <span class="media__mark" aria-hidden="true">S</span>
    ${tag ? `<span class="media__tag">${escapeHtml(tag)}</span>` : ''}
    <span class="media__label">Image placeholder</span>
    ${extra}
  </div>`;
}

/** Applies CMS copy to elements marked with data-site. */
function applySiteContent() {
  document.querySelectorAll('[data-site]').forEach(el => {
    const value = siteValue(el.dataset.site);
    if (!value) return;

    if (el.hasAttribute('data-site-rich')) {
      el.innerHTML = renderInline(value);
    } else {
      el.textContent = value;
    }

    if (el.dataset.sitePrefix === 'tel') {
      el.setAttribute('href', 'tel:' + value.replace(/[^\d+]/g, ''));
    } else if (el.dataset.sitePrefix === 'mailto') {
      el.setAttribute('href', 'mailto:' + value.trim());
    }
    if (el.dataset.siteHref) {
      const href = siteValue(el.dataset.siteHref);
      if (href) el.setAttribute('href', href);
    }
  });
}

/**
 * Page photos borrow the first gallery tile in their category, so one photo editor fills
 * the hero, the about block and the dining block as well as the gallery itself.
 */
function applyPagePhotos() {
  const used = new Set();

  // The hero already uses one of the gallery photos. Mark it as taken so the about
  // block below does not repeat the same picture.
  const heroPhoto = document.querySelector('.hero__aside .media__img');
  if (heroPhoto) {
    const src = (heroPhoto.getAttribute('src') || '').replace(/^\/+/, '');
    if (src) used.add(src);
  }

  document.querySelectorAll('[data-site-media]').forEach(el => {
    // Earlier categories win, and a photo already used elsewhere on the page is skipped
    // so the hero and about blocks do not show the same picture.
    const categories = el.dataset.siteMedia.split(/\s+/).filter(Boolean);
    let item = null;
    for (const category of categories) {
      item = siteGallery.find(tile => tile.image_path && tile.category === category
        && !used.has(tile.image_path));
      if (item) break;
    }
    if (!item) {
      item = siteGallery.find(tile => tile.image_path && categories.includes(tile.category));
    }
    if (!item) return;
    used.add(item.image_path);

    const tag = el.querySelector('.media__tag');
    const url = item.image_path.startsWith('/') ? item.image_path : '/' + item.image_path;
    const alt = item.caption || item.title;

    el.classList.add('media--photo');
    el.removeAttribute('role');
    el.removeAttribute('aria-label');
    el.innerHTML = `<img class="media__img" src="${escapeHtml(url)}" alt="${escapeHtml(alt)}" loading="lazy" decoding="async" />`
      + (tag ? `<span class="media__tag media__tag--photo">${escapeHtml(tag.textContent)}</span>` : '');

    const caption = el.parentElement && el.parentElement.querySelector('.hero__caption');
    if (caption) {
      caption.innerHTML = '<span class="hero__caption-dot" aria-hidden="true"></span>'
        + escapeHtml(alt);
    }
  });
}

async function initSite() {
  await fetchSite();
  applySiteContent();
  applyPagePhotos();
  if (typeof window.renderGallery === 'function') window.renderGallery();
}

/* ── Authentic guest reviews (scraped from Booking.com and Agoda) ──────────── */

const reviews = [
  {
    author: 'Ma-Ann',
    location: 'Philippines',
    travelerType: 'Couple',
    room: 'Deluxe Queen Room',
    stay: 'Stayed 1 night in October 2026',
    rating: 10,
    text: '10.0 Exceptional',
    source: 'agoda',
    sourceUrl: 'https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3'
  },
  {
    author: 'Julianne',
    location: 'Philippines',
    travelerType: 'Group',
    room: 'Classic Quadruple Room',
    stay: 'Stayed 2 nights in March 2026',
    rating: 10,
    text: '10.0 Exceptional',
    source: 'agoda',
    sourceUrl: 'https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3'
  },
  {
    author: 'Maria',
    location: 'Philippines',
    travelerType: 'Group',
    room: 'Classic Quadruple Room',
    stay: 'Stayed 2 nights in April 2026',
    rating: 9.6,
    text: '9.6 Exceptional',
    source: 'agoda',
    sourceUrl: 'https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3'
  },
  {
    author: 'Carlo',
    location: 'United States',
    travelerType: 'Couple',
    room: 'Deluxe Queen Room',
    stay: 'Stayed 2 nights in February 2026',
    rating: 10,
    text: '10.0 Exceptional',
    source: 'agoda',
    sourceUrl: 'https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3'
  },
  {
    author: 'Stephanie',
    location: 'Philippines',
    travelerType: 'Solo traveler',
    room: 'Standard Double Room',
    stay: 'Stayed 3 nights in August 2026',
    rating: 8.8,
    text: '8.8 Excellent',
    source: 'agoda',
    sourceUrl: 'https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3'
  },
  {
    author: 'Rhea',
    location: 'Philippines',
    travelerType: 'Group',
    room: 'Four-Bedroom House',
    stay: 'Stayed 1 night in December 2025',
    rating: 10,
    text: '10.0 Exceptional',
    source: 'agoda',
    sourceUrl: 'https://www.agoda.com/sergi-s-resort-and-hotel/hotel/palompon-ph.html?cid=1844104&ds=elOreWga%2BfgSwQC3'
  }
];

/* ── State ─────────────────────────────────────────────────────────── */

let selectedRoomId = null;
let selectedRoomRate = null;   // API rate_per_night (source of truth for pricing)
let selectedRoomPricing = null; // API priced total for the stay (rules, charges)
let selectedRoomName = null;   // API room name (source of truth for booking)
let checkInDate = '';
let checkOutDate = '';
let checkInTime = '';           // guest-chosen arrival clock, HH:MM
let checkOutTime = '';          // guest-chosen departure clock, HH:MM
let numGuests = 2;
let estimatedTotal = 0;
let nights = 0;
let bookingSubmitting = false;
let bookingTrigger = null;     // element that opened the modal, for focus return

/* ── Elements ──────────────────────────────────────────────────────── */

const els = {
  header: document.getElementById('site-header'),
  navToggle: document.getElementById('nav-toggle'),
  navList: document.getElementById('nav-list'),
  bookingModal: document.getElementById('booking-modal'),
  bookingBackdrop: document.getElementById('booking-backdrop'),
  bookingClose: document.getElementById('booking-close'),
  bookingForm: document.getElementById('booking-form'),
  bookingMsg: document.getElementById('booking-msg'),
  bookingSuccess: document.getElementById('booking-success'),
  numGuestsInput: document.getElementById('num-guests'),
  btnCheckAvailability: document.getElementById('btn-check-availability'),
  panelDates: document.getElementById('panel-dates'),
  panelRooms: document.getElementById('panel-rooms'),
  panelDetails: document.getElementById('panel-details'),
  roomOptions: document.getElementById('room-options'),
  availabilityResults: document.getElementById('availability-results'),
  btnContinueDetails: document.getElementById('btn-continue-details'),
  btnChangeDates: document.getElementById('btn-change-dates'),
  btnChangeRoom: document.getElementById('btn-change-room'),
  bookingSubmit: document.getElementById('booking-submit'),
  summaryCheckin: document.getElementById('summary-checkin'),
  summaryCheckout: document.getElementById('summary-checkout'),
  summaryNights: document.getElementById('summary-nights'),
  summaryGuests: document.getElementById('summary-guests'),
  summaryRoom: document.getElementById('summary-room'),
  summaryTotal: document.getElementById('summary-total'),
  roomBanner: document.getElementById('room-banner'),
  roomBannerImg: document.getElementById('room-banner-img'),
  roomBannerEmpty: document.getElementById('room-banner-empty'),
  roomBannerType: document.getElementById('room-banner-type'),
  roomBannerName: document.getElementById('room-banner-name'),
  roomBannerRate: document.getElementById('room-banner-rate')
};

/* ── Initialization ───────────────────────────────────────────────── */

document.addEventListener('DOMContentLoaded', () => {
  initNav();
  initFaq();
  initGallery();
  initTestimonials();
  initBooking();
  initChat();
  initSmoothScroll();
  initScrollEffects();
  initScrollProgress();
  initReveals();
  initToastContainer();
  initAvailabilityModal();
  document.querySelectorAll('[data-deposit-close]').forEach(el => el.addEventListener('click', closeDepositModal));
  document.addEventListener('keydown', (e) => {
    const m = document.getElementById('deposit-modal');
    if (e.key === 'Escape' && m && m.classList.contains('open')) closeDepositModal();
  });
  initSite();
  initRooms();

});

/* ── Rooms Rendering (public display) ──────────────────────────────── */

/** Merged room list (live DB records + local display assets), used by cards and the booking modal. */
let rooms = [];

async function initRooms() {
  const grid = document.getElementById('room-grid');
  if (!grid) return;

  renderRoomSkeletons(grid);
  await fetchRooms();
  rooms = mergeRooms();
  renderRooms(rooms);
}

function renderRoomSkeletons(grid) {
  grid.innerHTML = Array.from({ length: 3 }).map(() => `
    <div class="room-card room-card--skeleton" aria-hidden="true">
      <div class="skeleton skeleton--image"></div>
      <div class="room-body">
        <div class="skeleton skeleton--line skeleton--w60"></div>
        <div class="skeleton skeleton--line skeleton--w90"></div>
        <div class="skeleton skeleton--line skeleton--w40"></div>
      </div>
    </div>
  `).join('');
}

function renderEmptyRooms(grid) {
  grid.innerHTML = `
    <div class="room-empty">
      <p class="room-empty__title">Room list is being updated</p>
      <p class="room-empty__text">Our accommodations could not be loaded right now. Please call our front desk at <a href="tel:+639056183919">+63 905 618 3919</a> and we will hold a room for you.</p>
    </div>
  `;
}

function renderRooms(roomList) {
  const grid = document.getElementById('room-grid');
  if (!grid) return;

  if (!roomList.length) {
    renderEmptyRooms(grid);
    return;
  }

  grid.innerHTML = roomList.map(room => `
    <article class="room-card" data-room-id="${room.id}" tabindex="0" role="button" aria-label="Book ${escapeHtml(room.name)}, ${escapeHtml(room.rateDisplay)}">
      ${mediaBlock({
        imagePath: room.imagePath,
        alt: room.name + " at Sergi's Beach Resort",
        tag: room.tag,
        modifier: 'media--room room-media',
        extra: `<span class="room-badge">${escapeHtml(room.capacityDisplay)}</span>`
      })}
      <div class="room-body">
        <div class="room-heading">
          <h3>${escapeHtml(room.name)}</h3>
          <span class="room-type">${escapeHtml(room.type)}</span>
        </div>
        ${room.beds ? `<p class="room-beds">${escapeHtml(room.beds)}</p>` : ''}
        ${room.highlights ? `<p class="room-highlights">${escapeHtml(room.highlights)}</p>` : ''}
        ${room.amenities.length ? `<ul class="room-amenities">
          ${room.amenities.slice(0, 3).map(a => `<li class="room-amenity">${escapeHtml(a)}</li>`).join('')}
        </ul>` : ''}
      </div>
      <div class="room-footer">
        <div class="room-price">
          <span class="room-price__amount">${formatMoney(room.rate_per_night || 0)}</span>
          <span class="room-price__unit">per night</span>
        </div>
        <span class="btn btn-primary btn-sm">Book this room</span>
      </div>
    </article>
  `).join('');

  grid.querySelectorAll('.room-card').forEach(card => {
    const openCard = () => {
      const roomId = parseInt(card.dataset.roomId, 10);
      bookingTrigger = card;
      openBookingModal(roomId);
    };
    card.addEventListener('click', openCard);
    card.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        openCard();
      }
    });
  });
}

/* ── Availability modal ────────────────────────────────────────────── */

function initAvailabilityModal() {
  const modal = document.getElementById('availability-modal');
  const form = document.getElementById('availability-form');
  if (!modal || !form) return;

  const checkInField = createDateField({ inputId: 'availability-check-in', pickerId: 'availability-check-in-picker', errorId: 'availability-check-in-error' });
  const checkOutField = createDateField({ inputId: 'availability-check-out', pickerId: 'availability-check-out-picker', errorId: 'availability-check-out-error' });
  const checkInTimeInput = document.getElementById('availability-check-in-time');
  const checkOutTimeInput = document.getElementById('availability-check-out-time');
  const formError = document.getElementById('availability-error');
  const guestsInput = document.getElementById('availability-guests');
  const closeEls = modal.querySelectorAll('[data-availability-close]');

  let triggerEl = null;
  let timeTouched = false;
  [checkInTimeInput, checkOutTimeInput].forEach(input => {
    input?.addEventListener('input', () => { timeTouched = true; });
  });

  const setFormError = (message) => {
    if (!formError) return;
    formError.textContent = message || '';
    formError.classList.toggle('is-visible', Boolean(message));
  };

  const today = toIsoDate(new Date());
  checkInField.picker.min = today;
  checkOutField.picker.min = today;
  if (!checkInField.getIso()) checkInField.setIso(today);
  if (!checkOutField.getIso()) checkOutField.setIso(addDays(today, 2));
  if (checkInTimeInput && !checkInTimeInput.value) checkInTimeInput.value = standardTimes.checkInTime;
  if (checkOutTimeInput && !checkOutTimeInput.value) checkOutTimeInput.value = standardTimes.checkOutTime;

  const validateOrder = () => {
    const inIso = checkInField.getIso();
    const outIso = checkOutField.getIso();
    if (inIso && outIso && outIso <= inIso) {
      checkOutField.setError('Check-out must be after check-in.');
      return false;
    }
    return true;
  };

  const openModal = (trigger) => {
    triggerEl = trigger || null;

    // A mobile menu may be open behind the dialog.
    document.getElementById('nav-list')?.classList.remove('active');
    document.getElementById('main-nav')?.classList.remove('open');
    document.getElementById('site-header')?.classList.remove('nav-open');
    document.getElementById('nav-toggle')?.setAttribute('aria-expanded', 'false');
    document.body.classList.remove('no-scroll');

    // Dates go stale if the page stays open past midnight.
    const now = toIsoDate(new Date());
    checkInField.picker.min = now;
    checkOutField.picker.min = now;
    const inIso = checkInField.getIso();
    if (!inIso || inIso < now) checkInField.setIso(now);
    const outIso = checkOutField.getIso();
    if (!outIso || outIso <= checkInField.getIso()) checkOutField.setIso(addDays(checkInField.getIso(), 2));

    // The house times may arrive after the modal is first wired, so refresh them
    // until the guest edits one of the fields.
    if (!timeTouched) {
      if (checkInTimeInput) checkInTimeInput.value = standardTimes.checkInTime;
      if (checkOutTimeInput) checkOutTimeInput.value = standardTimes.checkOutTime;
    }

    checkInField.setError('');
    checkOutField.setError('');
    setFormError('');
    modal.classList.add('open');
    modal.setAttribute('aria-hidden', 'false');
    document.body.style.overflow = 'hidden';
    checkInField.input.focus({ preventScroll: true });
  };

  const closeModal = () => {
    if (!modal.classList.contains('open')) return;
    modal.classList.remove('open');
    modal.setAttribute('aria-hidden', 'true');
    if (!document.getElementById('booking-modal')?.classList.contains('open')) {
      document.body.style.overflow = '';
    }
    if (triggerEl) {
      triggerEl.focus({ preventScroll: true });
      triggerEl = null;
    }
  };

  document.querySelectorAll('[data-availability-open]').forEach(trigger => {
    trigger.addEventListener('click', () => openModal(trigger));
  });

  closeEls.forEach(el => el.addEventListener('click', closeModal));

  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && modal.classList.contains('open')) closeModal();
  });

  // Keep focus inside the dialog while it is open.
  modal.addEventListener('keydown', (e) => {
    if (e.key !== 'Tab') return;
    const focusables = Array.from(modal.querySelectorAll('button, input, select, a[href]'))
      .filter(el => !el.disabled && el.tabIndex >= 0 && el.offsetParent !== null);
    if (!focusables.length) return;
    const first = focusables[0];
    const last = focusables[focusables.length - 1];
    if (e.shiftKey && document.activeElement === first) {
      e.preventDefault();
      last.focus();
    } else if (!e.shiftKey && document.activeElement === last) {
      e.preventDefault();
      first.focus();
    }
  });

  checkInField.input.addEventListener('input', () => {
    checkOutField.picker.min = checkInField.getIso() || toIsoDate(new Date());
  });

  checkInField.input.addEventListener('blur', () => {
    validateDateField(checkInField, 'check-in');
    validateOrder();
  });

  checkOutField.input.addEventListener('blur', () => {
    validateDateField(checkOutField, 'check-out');
    validateOrder();
  });

  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const checkIn = validateDateField(checkInField, 'check-in', { required: true });
    const checkOut = validateDateField(checkOutField, 'check-out', { required: true });

    if (!checkIn) {
      checkInField.input.focus();
      return;
    }
    if (!checkOut) {
      checkOutField.input.focus();
      return;
    }

    if (checkOut <= checkIn) {
      checkOutField.setError('Check-out must be after check-in.');
      checkOutField.input.focus();
      return;
    }

    const inTime = checkInTimeInput ? normalizeClockInput(checkInTimeInput.value) : '';
    const outTime = checkOutTimeInput ? normalizeClockInput(checkOutTimeInput.value) : '';
    if (!inTime || !outTime) {
      setFormError('Choose your arrival and departure times.');
      return;
    }

    const source = triggerEl;
    closeModal();
    openBookingModal(null, source, {
      checkIn,
      checkOut,
      checkInTime: inTime,
      checkOutTime: outTime,
      guests: parseInt(guestsInput.value, 10) || 2,
      autoCheck: true
    });
  });
}

/** Local-time YYYY-MM-DD. toISOString() converts to UTC first, which shifts the date
    back a day east of Greenwich and breaks date arithmetic near midnight. */
function toIsoDate(date) {
  const pad = value => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function addDays(isoDate, days) {
  const d = new Date(isoDate + 'T00:00:00');
  d.setDate(d.getDate() + days);
  return toIsoDate(d);
}

/* ── Date fields: typed MM/DD/YYYY plus the native calendar ───────── */

/** YYYY-MM-DD to the MM/DD/YYYY a guest types and reads. */
function isoToDateText(iso) {
  if (!iso) return '';
  const [year, month, day] = iso.split('-');
  if (!year || !month || !day) return '';
  return `${month}/${day}/${year}`;
}

/** Parse a typed MM/DD/YYYY date; `iso` is empty when the text is unusable. */
function parseTypedDate(text) {
  const raw = String(text || '').trim();
  if (!raw) return { iso: '', error: '' };

  // Accept a pasted ISO date as well as the MM/DD/YYYY the placeholder shows.
  const isoMatch = raw.match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/);
  const match = isoMatch
    ? [raw, isoMatch[2], isoMatch[3], isoMatch[1]]
    : raw.match(/^(\d{1,2})\/(\d{1,2})\/(\d{4})$/);
  if (!match) return { iso: '', error: 'Enter the date as MM/DD/YYYY, e.g. 12/24/2026.' };

  const month = Number(match[1]);
  const day = Number(match[2]);
  const year = Number(match[3]);
  if (year < 1900 || year > 2200) return { iso: '', error: 'Enter a valid four-digit year.' };

  const date = new Date(year, month - 1, day);
  if (date.getMonth() !== month - 1 || date.getDate() !== day) {
    return { iso: '', error: 'That date does not exist. Check the month and day.' };
  }

  return { iso: toIsoDate(date), error: '' };
}

/** Insert slashes as digits are typed, keeping the caret beside the last digit touched. */
function formatTypedDate(input) {
  const raw = input.value;

  // Pasting a full ISO date (YYYY-MM-DD) must not be read as MM/DD/YYYY digits —
  // "2026-12-27" used to become "20/26/1227" and fail validation.
  const typedIso = raw.trim().match(/^(\d{4})-(\d{1,2})-(\d{1,2})$/);
  if (typedIso) {
    input.value = isoToDateText(
      `${typedIso[1]}-${typedIso[2].padStart(2, '0')}-${typedIso[3].padStart(2, '0')}`);
    input.setSelectionRange(input.value.length, input.value.length);
    return;
  }
  const caret = input.selectionStart == null ? raw.length : input.selectionStart;
  const digitsBeforeCaret = raw.slice(0, caret).replace(/\D/g, '').length;
  const digits = raw.replace(/\D/g, '').slice(0, 8);

  let formatted = '';
  for (let i = 0; i < digits.length; i++) {
    if (i === 2 || i === 4) formatted += '/';
    formatted += digits[i];
  }
  if (formatted === raw) return;

  input.value = formatted;

  let pos = 0;
  let seen = 0;
  while (pos < formatted.length && seen < digitsBeforeCaret) {
    if (/\d/.test(formatted[pos])) seen++;
    pos++;
  }
  // Stepping past the month keeps "12/" in front of the caret.
  if (formatted[pos] === '/' && digitsBeforeCaret > 0 && digitsBeforeCaret % 2 === 0) pos++;
  input.setSelectionRange(pos, pos);
}

/**
 * A native time input already gives "HH:MM"; typed values are tidied the same
 * way so the API always receives a real clock time. Returns '' when unusable.
 */
function normalizeClockInput(value) {
  const match = /^(\d{1,2}):(\d{2})/.exec(String(value == null ? '' : value).trim());
  if (!match) return '';
  const hours = Number(match[1]);
  const minutes = Number(match[2]);
  if (hours > 23 || minutes > 59) return '';
  return `${String(hours).padStart(2, '0')}:${match[2]}`;
}

/**
 * Wire one date field: a text input for typing and a hidden native date input
 * behind the calendar button. Returns null when the markup is absent.
 */
function createDateField({ inputId, pickerId, errorId, onChange }) {
  const input = document.getElementById(inputId);
  const picker = document.getElementById(pickerId);
  const button = document.querySelector(`.date-field__button[data-date-picker="${inputId}"]`);
  const errorEl = errorId ? document.getElementById(errorId) : null;
  if (!input || !picker || !button) return null;

  const setError = (message) => {
    input.classList.toggle('input-error', Boolean(message));
    if (message) input.setAttribute('aria-invalid', 'true');
    else input.removeAttribute('aria-invalid');
    if (errorEl) {
      errorEl.textContent = message || '';
      errorEl.classList.toggle('is-visible', Boolean(message));
    }
  };

  /** Keep the hidden picker on whatever valid date the text currently holds. */
  const syncPicker = () => {
    picker.value = parseTypedDate(input.value).iso;
  };

  input.addEventListener('input', () => {
    formatTypedDate(input);
    syncPicker();
    setError('');
    if (onChange) onChange();
  });

  // Tidy "1/5/2027" into "01/05/2027" once the guest leaves the field.
  input.addEventListener('blur', () => {
    const { iso } = parseTypedDate(input.value);
    if (iso) input.value = isoToDateText(iso);
    syncPicker();
  });

  button.addEventListener('click', () => {
    syncPicker();
    try {
      if (typeof picker.showPicker === 'function') picker.showPicker();
      else picker.focus();
    } catch (err) {
      picker.focus();
    }
  });

  picker.addEventListener('change', () => {
    input.value = isoToDateText(picker.value);
    syncPicker();
    setError('');
    if (onChange) onChange();
  });

  return {
    input,
    picker,
    setError,
    getIso: () => parseTypedDate(input.value).iso,
    setIso(iso) {
      input.value = isoToDateText(iso);
      picker.value = iso || '';
      setError('');
    }
  };
}

/** Validate a typed date, show its inline error, and return ISO (or ''). */
function validateDateField(field, label, { required = false } = {}) {
  const text = field.input.value.trim();
  const niceLabel = label.charAt(0).toUpperCase() + label.slice(1);

  if (!text) {
    field.setError(required ? `Please enter a ${label} date.` : '');
    return '';
  }

  const { iso, error } = parseTypedDate(text);
  if (error) {
    field.setError(error);
    return '';
  }

  if (iso < toIsoDate(new Date())) {
    field.setError(`${niceLabel} cannot be in the past.`);
    return '';
  }

  field.setError('');
  return iso;
}

/* ── Navigation ───────────────────────────────────────────────────── */

function initNav() {
  const toggle = els.navToggle;
  const links = els.navList;

  const navPanel = document.getElementById('main-nav');
  const header = els.header;

  const setMenu = (open) => {
    links.classList.toggle('active', open);
    if (navPanel) navPanel.classList.toggle('open', open);
    header.classList.toggle('nav-open', open);
    document.body.classList.toggle('no-scroll', open);
    toggle.setAttribute('aria-expanded', String(open));
  };

  if (toggle && links) {
    toggle.addEventListener('click', () => {
      setMenu(!links.classList.contains('active'));
    });
  }

  // Close mobile menu on link click
  document.querySelectorAll('.nav-list a').forEach(link => {
    link.addEventListener('click', () => setMenu(false));
  });

  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && links && links.classList.contains('active')) setMenu(false);
  });
  window.addEventListener('scroll', () => {
    if (window.scrollY > 60) {
      header.classList.add('scrolled');
    } else {
      header.classList.remove('scrolled');
    }
  });
}

/* ── Scroll Effects: active nav ───────────────────────────────────── */

function initScrollEffects() {
  const sections = ['home', 'about', 'rooms', 'gallery', 'day-tour', 'dining', 'amenities', 'contact'];
  const navLinks = document.querySelectorAll('.nav-list a');

  const setActive = () => {
    const marker = window.innerHeight * 0.35;
    let activeId = null;

    for (const id of sections) {
      const el = document.getElementById(id);
      if (!el) continue;
      const rect = el.getBoundingClientRect();
      if (rect.top <= marker && rect.bottom > marker) {
        activeId = id;
        break;
      }
    }

    navLinks.forEach(link => {
      const isActive = link.getAttribute('href') === `#${activeId}`;
      link.classList.toggle('active', isActive);
      if (isActive) link.setAttribute('aria-current', 'location');
      else link.removeAttribute('aria-current');
    });
  };

  let ticking = false;
  const requestUpdate = () => {
    if (ticking) return;
    ticking = true;
    window.requestAnimationFrame(() => {
      ticking = false;
      setActive();
    });
  };

  setActive();
  window.addEventListener('scroll', requestUpdate, { passive: true });
  window.addEventListener('resize', requestUpdate);
}

/* ── Scroll progress & reveal-on-scroll ─────────────────────────── */

function initScrollProgress() {
  const bar = document.getElementById('scroll-progress');
  if (!bar) return;

  const update = () => {
    const max = document.documentElement.scrollHeight - window.innerHeight;
    const ratio = max > 0 ? Math.min(1, Math.max(0, window.scrollY / max)) : 0;
    bar.style.transform = `scaleX(${ratio})`;
  };

  update();
  window.addEventListener('scroll', update, { passive: true });
  window.addEventListener('resize', update);
}

function initReveals() {
  const items = document.querySelectorAll('[data-reveal]');
  if (!items.length) return;

  if (prefersReduced || typeof IntersectionObserver === 'undefined') {
    items.forEach(el => el.classList.add('is-visible'));
    return;
  }

  const observer = new IntersectionObserver((entries) => {
    entries.forEach(entry => {
      if (entry.isIntersecting) {
        entry.target.classList.add('is-visible');
        observer.unobserve(entry.target);
      }
    });
  }, { threshold: 0.12, rootMargin: '0px 0px -8% 0px' });

  items.forEach(el => observer.observe(el));
}

/* ── FAQ Accordion ─────────────────────────────────────────────────── */

function initFaq() {
  document.querySelectorAll('.faq-question').forEach(btn => {
    btn.addEventListener('click', () => {
      const item = btn.closest('.faq-item');
      const open = item.classList.toggle('open');
      btn.setAttribute('aria-expanded', open);
    });
  });
}

/* ── Smooth Scroll ─────────────────────────────────────────────────── */

function initSmoothScroll() {
  document.querySelectorAll('a[href^="#"]').forEach(link => {
    link.addEventListener('click', (e) => {
      const href = link.getAttribute('href');
      if (href.length > 1) {
        const target = document.querySelector(href);
        if (target) {
          e.preventDefault();
          target.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      }
    });
  });
}

/* ── Gallery with Lightbox ─────────────────────────────────────────── */

function initGallery() {
  const grid = document.getElementById('gallery-grid');
  if (!grid) return;

  let currentFilter = 'all';
  let currentSet = [];
  let currentIndex = 0;

  function renderGallery() {
    currentSet = siteGallery
      .filter(item => currentFilter === 'all' || item.category === currentFilter)
      .sort((a, b) => (a.sort_order || 0) - (b.sort_order || 0) || a.id - b.id)
      .slice(0, GALLERY_LIMIT);

    if (!currentSet.length) {
      grid.innerHTML = `<p class="gallery-empty">${siteLoaded
        ? 'Gallery photos are being prepared. Please check back soon.'
        : 'Loading gallery…'}</p>`;
      return;
    }

    grid.innerHTML = currentSet
      .map((item, idx) => `
        <div class="gallery-item" data-index="${idx}" role="button" tabindex="0" aria-label="View photo: ${escapeHtml(item.caption || item.title)}">
          ${mediaBlock({
            imagePath: item.image_path,
            alt: item.caption || item.title
          })}
          <span class="gallery-item__tag">${escapeHtml(item.title)}</span>
          <div class="gallery-overlay">
            <span class="view-btn">View photo</span>
          </div>
        </div>
      `).join('');

    grid.querySelectorAll('.gallery-item').forEach(item => {
      const index = parseInt(item.dataset.index, 10);
      const openLightbox = () => openLightboxGallery(index);
      item.addEventListener('click', openLightbox);
      item.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          openLightbox();
        }
      });
    });
  }

  // Filter buttons
  document.querySelectorAll('.filter-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      document.querySelectorAll('.filter-btn').forEach(b => {
        b.classList.remove('active');
        b.setAttribute('aria-selected', 'false');
      });
      btn.classList.add('active');
      btn.setAttribute('aria-selected', 'true');
      currentFilter = btn.dataset.filter;
      renderGallery();
    });
  });

  renderGallery();

  // Lightbox
  const lightbox = document.createElement('div');
  lightbox.className = 'lightbox';
  lightbox.setAttribute('aria-modal', 'true');
  lightbox.setAttribute('role', 'dialog');
  lightbox.setAttribute('aria-label', 'Image gallery lightbox');
  lightbox.innerHTML = `
    <button class="lightbox-close" type="button" aria-label="Close gallery">&times;</button>
    <div class="lightbox-content">
      <div class="lightbox-media-holder"></div>
      <div class="lightbox-caption"></div>
    </div>
    <div class="lightbox-nav">
      <button class="lightbox-prev" type="button" aria-label="Previous image">&#10094;</button>
      <button class="lightbox-next" type="button" aria-label="Next image">&#10095;</button>
    </div>
  `;
  document.body.appendChild(lightbox);

  const lbHolder = lightbox.querySelector('.lightbox-media-holder');
  const lbCaption = lightbox.querySelector('.lightbox-caption');
  const lbClose = lightbox.querySelector('.lightbox-close');
  const lbPrev = lightbox.querySelector('.lightbox-prev');
  const lbNext = lightbox.querySelector('.lightbox-next');

  function showLightbox(index) {
    if (!currentSet.length) return;
    currentIndex = index;
    const item = currentSet[currentIndex];
    lbHolder.innerHTML = mediaBlock({
      imagePath: item.image_path,
      alt: item.caption || item.title,
      tag: item.title,
      modifier: 'lightbox-media'
    });
    lbCaption.textContent = item.caption || item.title;
    lightbox.classList.add('open');
    document.body.style.overflow = 'hidden';
    lbClose.focus();
  }

  function closeLightbox() {
    lightbox.classList.remove('open');
    document.body.style.overflow = '';
  }

  openLightboxGallery = (index) => { showLightbox(index); };
  window.renderGallery = renderGallery;

  lbClose.addEventListener('click', closeLightbox);
  lightbox.addEventListener('click', (e) => {
    if (e.target === lightbox) closeLightbox();
  });

  lbPrev.addEventListener('click', () => {
    currentIndex = (currentIndex - 1 + currentSet.length) % currentSet.length;
    showLightbox(currentIndex);
  });
  lbNext.addEventListener('click', () => {
    currentIndex = (currentIndex + 1) % currentSet.length;
    showLightbox(currentIndex);
  });

  lightbox.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') closeLightbox();
    if (e.key === 'ArrowLeft') { e.preventDefault(); lbPrev.click(); }
    if (e.key === 'ArrowRight') { e.preventDefault(); lbNext.click(); }
  });
}

/* ── Testimonials Rendering ──────────────────────────────────────────── */

function initTestimonials() {
  const grid = document.getElementById('testimonial-grid');
  if (!grid) return;

  grid.innerHTML = reviews.map((review, idx) => `
    <div class="testimonial-card">
      <div class="testimonial-header">
        <div class="testimonial-meta">
          <span class="testimonial-author">${escapeHtml(review.author)}</span>
          <span class="testimonial-location">${escapeHtml(review.location)} &bull; ${escapeHtml(review.travelerType)}</span>
        </div>
        <div class="testimonial-rating">
          <div class="testimonial-stars">${renderStars(review.rating)}</div>
          <span class="testimonial-score">${review.rating}</span>
        </div>
      </div>
      <div class="testimonial-body">
        <p class="testimonial-quote">${escapeHtml(review.text)}</p>
        <p class="testimonial-details">
          ${escapeHtml(review.room)} &bull; ${escapeHtml(review.stay)}
        </p>
      </div>
      <div class="testimonial-source">
        <span class="source-badge">${review.source.toUpperCase()}</span>
      </div>
    </div>
  `).join('');
}

/* ── Toast Container ──────────────────────────────────────────────── */

function initToastContainer() {
  if (!document.getElementById('toast-container')) {
    const container = document.createElement('div');
    container.id = 'toast-container';
    container.className = 'toast-container';
    document.body.appendChild(container);
  }
}

function showToast(message, type = 'success') {
  const container = document.getElementById('toast-container');
  const toast = document.createElement('div');
  toast.className = `toast ${type}`;
  toast.textContent = message;
  container.appendChild(toast);
  setTimeout(() => {
    toast.style.opacity = '0';
    toast.style.transform = 'translateX(100%)';
    setTimeout(() => toast.remove(), 300);
  }, 4000);
}

/* ── Chatbot (Socket.io) ─────────────────────────────────────────────── */

let chatSocket = null;
let chatCurrentConversationId = null;
let chatSessionToken = null;
let chatUnread = 0;
let chatJoined = false;
let chatEverConnected = false;
let chatHistoryLoaded = false;
const chatSeenMessageIds = new Set();

/** Guided booking state inside the chat widget. */
let chatFlow = null;
let chatLastBooking = null;
let chatLastContact = null;

const CHAT_SESSION_KEY = 'sergis-chat-session-v1';
const CHAT_WELCOME = 'Hello, and welcome to Sergi\'s Beach Resort. I can help with check-in and check-out times, room rates, amenities, dining or booking a room. What would you like to know?';

/** The conversation id and access token this browser saved, if any. */
function readChatSession() {
  try {
    const raw = localStorage.getItem(CHAT_SESSION_KEY);
    const saved = raw ? JSON.parse(raw) : null;
    if (saved && Number.isInteger(saved.conversationId) && typeof saved.token === 'string') {
      return saved;
    }
  } catch (err) {
    // Storage can be blocked; the chat still works for this visit.
  }
  return null;
}

function rememberChatSession(conversationId, token) {
  try {
    localStorage.setItem(CHAT_SESSION_KEY, JSON.stringify({ conversationId, token }));
  } catch (err) {
    // Storage can be blocked; the chat still works for this visit.
  }
}

/** One id per message, so a resend after a reconnect is not stored twice. */
function newChatClientId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `m${Date.now().toString(36)}${Math.random().toString(36).slice(2, 12)}`;
}

function rememberChatMessage(id) {
  if (Number.isInteger(id)) {
    chatSeenMessageIds.add(id);
  }
}

/** Joins the conversation this browser already has, or starts a new one. */
function joinChat() {
  if (chatJoined) return;
  chatJoined = true;
  sendChatJoin();
}

/**
 * The server creates a conversation on every join, so the widget only joins when
 * the guest first opens it. A reload reuses the saved conversation and token.
 */
function sendChatJoin() {
  const saved = readChatSession();
  chatSocket.emit('join', {
    conversationId: saved ? saved.conversationId : null,
    token: saved ? saved.token : null,
    guestName: 'Guest'
  });
}

function initChat() {
  const floatingBtn = document.getElementById('floating-chat');
  const toggleBtn = document.getElementById('chat-toggle');
  const panel = document.getElementById('chat-panel');
  const form = document.getElementById('chat-form');
  const input = document.getElementById('chat-input');
  const messages = document.getElementById('chat-messages');
  const badge = document.getElementById('chat-badge');

  if (!floatingBtn || !panel) return;

  // Connect Socket.io when the client is available; otherwise keep the panel usable.
  if (typeof io === 'function') {
    chatSocket = io(window.location.origin, { transports: ['websocket', 'polling'] });
  } else {
    chatSocket = { on() {}, emit() {} };
    appendSystemMessage('Live chat is offline right now. Please call the front desk at +63 905 618 3919.');
  }

  chatSocket.on('connect', () => {
    console.log('Chat connected');
  });

  chatSocket.on('disconnect', () => {
    appendSystemMessage('Connection lost. Reconnecting…');
  });

  // A reconnect gets a new server-side socket, so rejoin to pick up any
  // messages that arrived while the page was offline. The first connection is
  // skipped: a join sent before it connected is already buffered and flushed.
  chatSocket.on('connect', () => {
    if (chatEverConnected && chatJoined) {
      sendChatJoin();
    }
    chatEverConnected = true;
  });

  chatSocket.on('error', (data) => {
    appendSystemMessage((data && data.message)
      || 'Could not connect to chat. Please try again later.');
  });

  // Toggle floating button
  floatingBtn.addEventListener('click', () => {
    const isOpen = panel.classList.toggle('open');
    floatingBtn.setAttribute('aria-expanded', isOpen);
    if (isOpen) {
      joinChat();
      chatUnread = 0;
      updateBadge();
      toggleBtn.querySelector('i').className = 'fa-solid fa-xmark';
    } else {
      toggleBtn.querySelector('i').className = 'fa-solid fa-comments';
    }
  });

  // Close button inside panel
  toggleBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    panel.classList.remove('open');
    floatingBtn.setAttribute('aria-expanded', 'false');
    toggleBtn.querySelector('i').className = 'fa-solid fa-comments';
  });

  renderChatOptions(CHAT_DEFAULT_OPTIONS);

  // The server answers with the conversation id and its access token. The token
  // is stored so this browser can resume the conversation after a reload.
  chatSocket.on('joined', (data) => {
    chatCurrentConversationId = data.conversationId;
    chatSessionToken = data.token || null;
    rememberChatSession(data.conversationId, chatSessionToken);

    const history = data.messages || [];
    if (!chatHistoryLoaded) {
      chatHistoryLoaded = true;
      renderChatHistory(history);
    } else {
      appendMissedChatMessages(history);
    }
    if (!chatFlow) {
      renderChatOptions(CHAT_DEFAULT_OPTIONS);
    }
  });

  // Receive message
  chatSocket.on('message', (data) => {
    if (data.conversationId !== chatCurrentConversationId) return;
    rememberChatMessage(data.messageId);

    // The guest's own message is echoed back with the AI reply; don't duplicate it.
    // Remember the stored AI id too, otherwise the reconnect history poll draws
    // the same answer a second time.
    if (data.aiMessage) {
      rememberChatMessage(data.aiMessage.id);
    }
    if (data.booking) {
      chatLastBooking = data.booking;
      chatLastContact = (data.slots && data.slots.contact) || chatLastContact;
    }
    if (Array.isArray(data.aiMessages) && data.aiMessages.length) {
      renderTypedChatMessages(data.aiMessages);
    } else if (data.aiReply) {
      appendAiMessage(data.aiReply);
    }

    // A typed booking request opens the same guided flow as the reply chip.
    if (data.action === 'book') {
      beginChatBooking(true, data.slots);
    }

    if (panel.classList.contains('open')) {
      chatUnread = 0;
      updateBadge();
    } else {
      chatUnread++;
      updateBadge();
    }
  });

  // A reply typed by staff in the desktop app is written to MySQL, not through
  // this socket. The server polls for it and forwards it to this conversation.
  chatSocket.on('staff-reply', (data) => {
    if (!data || data.conversationId !== chatCurrentConversationId) return;
    if (chatSeenMessageIds.has(data.messageId)) return;
    rememberChatMessage(data.messageId);
    appendStaffMessageHtml(data.senderName || 'Staff', data.message);
    if (panel.classList.contains('open')) {
      chatUnread = 0;
      scrollMessages();
    } else {
      chatUnread++;
    }
    updateBadge();
  });

  // Send message
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const text = input.value.trim();
    if (!text) return;
    if (!chatCurrentConversationId) {
      appendAiMessage('Chat is still connecting — give me one moment, then send that again.');
      return;
    }

    input.value = '';
    sendChatText(text);
  });
}

/* ── Guided chat: quick replies and in-chat booking ─────────────────── */

const CHAT_DEFAULT_OPTIONS = [
  { label: 'Book a room', action: 'book' },
  { label: 'Room rates', action: 'text', text: 'What are your room rates?' },
  { label: 'Check-in & check-out', action: 'text', text: 'What time is check-in and check-out?' },
  { label: 'How to get here', action: 'text', text: 'How do I get to the resort from Palompon port?' },
  { label: 'Talk to the front desk', action: 'text', text: 'Can I talk to the front desk?' }
];

/** Renders the tappable replies above the message box. */
function renderChatOptions(options) {
  const box = document.getElementById('chat-quick');
  if (!box) return;

  box.innerHTML = '';
  if (!options || !options.length) {
    box.hidden = true;
    return;
  }

  box.hidden = false;
  options.forEach(option => {
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'chat-choice' + (option.meta ? ' chat-choice--wide' : '');
    button.innerHTML = option.meta
      ? `<span class="chat-choice__label">${escapeHtml(option.label)}</span>
         <span class="chat-choice__meta">${escapeHtml(option.meta)}</span>`
      : escapeHtml(option.label);
    button.addEventListener('click', () => handleChatChoice(option));
    box.appendChild(button);
  });
}

function handleChatChoice(option) {
  switch (option.action) {
    case 'book':
      beginChatBooking();
      break;
    case 'room':
      chooseChatRoom(option.roomId);
      break;
    case 'rooms':
      renderChatRoomChoices();
      break;
    case 'dates':
      appendChatDateCard();
      renderChatOptions([{ label: 'Cancel booking', action: 'cancel' }]);
      break;
    case 'cancel':
      cancelChatBooking();
      break;
    case 'cancel_booking':
      cancelChatBookingApi(option.payload);
      break;
    default:
      sendChatText(option.text);
  }
}

/** A normal guest message: the server's assistant answers it. */
function sendChatText(text) {
  appendUserMessage(text);
  if (!chatCurrentConversationId) return;
  chatSocket.emit('message', {
    conversationId: chatCurrentConversationId,
    senderType: 'guest',
    senderName: 'Guest',
    message: text,
    clientId: newChatClientId()
  });
}

/** A message from the booking flow, already answered in the widget. */
function chatGuestSaid(text) {
  appendUserMessage(text);
  if (!chatCurrentConversationId) return;
  chatSocket.emit('message', {
    conversationId: chatCurrentConversationId,
    senderType: 'guest',
    senderName: 'Guest',
    message: text,
    guided: true,
    clientId: newChatClientId()
  });
}

function chatIsoDate(offsetDays) {
  const date = new Date();
  date.setDate(date.getDate() + offsetDays);
  const pad = value => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;
}

function chatPrettyDate(iso) {
  if (!iso) return '';
  const [year, month, day] = iso.split('-').map(Number);
  return new Date(year, month - 1, day)
    .toLocaleDateString('en-PH', { weekday: 'short', month: 'short', day: 'numeric' });
}

function chatNights() {
  if (!chatFlow || !chatFlow.checkIn || !chatFlow.checkOut) return 0;
  return Math.max(0, Math.round(
    (new Date(chatFlow.checkOut) - new Date(chatFlow.checkIn)) / (1000 * 60 * 60 * 24)));
}

function chatMoney(value) {
  return formatMoney(Number(value) || 0);
}

function appendChatTyping() {
  const container = document.getElementById('chat-messages');
  const bubble = document.createElement('div');
  bubble.className = 'message ai chat-typing';
  bubble.innerHTML = `
    <div class="message-avatar" aria-hidden="true">AI</div>
    <div class="message-bubble"><span></span><span></span><span></span></div>
  `;
  container.appendChild(bubble);
  scrollMessages();
  return bubble;
}

/** Adds an assistant card (a small form) to the transcript. */
function appendChatCard(innerHtml) {
  const container = document.getElementById('chat-messages');
  const wrap = document.createElement('div');
  wrap.className = 'message ai';
  wrap.innerHTML = `<div class="message-avatar" aria-hidden="true">AI</div>${innerHtml}`;
  container.appendChild(wrap);
  scrollMessages();
  return wrap;
}

function setChatCardError(form, message) {
  const error = form.querySelector('.chat-card__error');
  if (!error) return;
  error.textContent = message;
  error.hidden = false;
}

function beginChatBooking(alreadyGreeted = false, slots) {
  chatFlow = { step: 'dates' };
  if (!alreadyGreeted) {
    chatGuestSaid("I'd like to book a room.");
    appendAiMessage('Happy to help. Choose your dates and how many guests are staying, and I will show you what is free.');
  }
  if (slots && (slots.checkIn || slots.checkOut || slots.guests)) {
    appendChatDateCard(slots);
  } else {
    appendChatDateCard();
  }
  renderChatOptions([{ label: 'Cancel booking', action: 'cancel' }]);
}

function appendChatDateCard(slots) {
  const today = chatIsoDate(0);
  const ci = (slots && slots.checkIn) || chatIsoDate(1);
  const co = (slots && slots.checkOut) || chatIsoDate(3);
  const g = (slots && slots.guests) || 2;
  const wrap = appendChatCard(`
    <form class="chat-card" novalidate>
      <p class="chat-card__title">Check availability</p>
      <label class="chat-card__field">Check in
        <input type="date" name="checkIn" value="${ci}" min="${today}" required />
      </label>
      <label class="chat-card__field">Check out
        <input type="date" name="checkOut" value="${co}" min="${today}" required />
      </label>
      <label class="chat-card__field">Guests
        <select name="guests">${Array.from({ length: 10 }, (_, i) =>
          `<option value="${i + 1}"${i + 1 === g ? ' selected' : ''}>${i + 1} guest${i ? 's' : ''}</option>`).join('')}</select>
      </label>
      <p class="chat-card__error" hidden></p>
      <button type="submit" class="chat-card__submit">Show available rooms</button>
    </form>
  `);

  const form = wrap.querySelector('form');
  const button = form.querySelector('.chat-card__submit');

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const checkIn = form.elements.checkIn.value;
    const checkOut = form.elements.checkOut.value;
    const guests = parseInt(form.elements.guests.value, 10) || 1;

    if (!checkIn || !checkOut) {
      setChatCardError(form, 'Choose both dates.');
      return;
    }
    if (checkOut <= checkIn) {
      setChatCardError(form, 'Check-out must be after check-in.');
      return;
    }

    button.disabled = true;
    button.textContent = 'Checking…';
    chatGuestSaid(`${chatPrettyDate(checkIn)} to ${chatPrettyDate(checkOut)} · ${guests} guest${guests === 1 ? '' : 's'}`);
    chatFlow = { step: 'rooms', checkIn, checkOut, guests };

    const typing = appendChatTyping();
    try {
      const res = await fetch(`${API_BASE}/api/rooms?checkIn=${encodeURIComponent(checkIn)}&checkOut=${encodeURIComponent(checkOut)}&guests=${encodeURIComponent(guests)}`, {
        headers: { 'Accept': 'application/json' }
      });
      const data = await res.json().catch(() => ({}));
      typing.remove();
      if (!res.ok) throw new Error(data.error || 'I could not check availability just now.');

      const available = (data.rooms || []).filter(room => Number(room.capacity) >= guests);
      if (!available.length) {
        wrap.remove();
        appendAiMessage(`I could not find a free room for ${guests} guest${guests === 1 ? '' : 's'} on those dates. Try different dates, or I can ask the front desk to help.`);
        renderChatOptions([
          { label: 'Try different dates', action: 'dates' },
          { label: 'Ask the front desk', action: 'text', text: 'Can the front desk help with availability for my dates?' }
        ]);
        return;
      }

      wrap.remove();
      chatFlow.rooms = available;
      appendAiMessage(`${available.length} room${available.length === 1 ? '' : 's'} available for ${chatNights()} night${chatNights() === 1 ? '' : 's'}. Choose one:`);
      renderChatRoomChoices();
    } catch (err) {
      typing.remove();
      button.disabled = false;
      button.textContent = 'Show available rooms';
      setChatCardError(form, err.message || 'Something went wrong. Please try again.');
    }
  });
}

function renderChatRoomChoices() {
  if (!chatFlow || !chatFlow.rooms) {
    appendChatDateCard();
    return;
  }
  const nights = chatNights();
  const options = chatFlow.rooms.map(room => {
    const pricing = room.pricing;
    const nightly = pricing ? pricing.effectiveNightly : room.rate_per_night;
    const total = pricing ? pricing.total : Number(room.rate_per_night) * nights;
    return {
      action: 'room',
      roomId: room.id,
      label: room.name,
      meta: `${chatMoney(nightly)}/night · ${nights} night${nights === 1 ? '' : 's'} · ${chatMoney(total)} total · sleeps ${room.capacity}`
    };
  });
  options.push({ label: 'Cancel booking', action: 'cancel' });
  renderChatOptions(options);
}

function chooseChatRoom(roomId) {
  if (!chatFlow || !chatFlow.rooms) return;
  const room = chatFlow.rooms.find(item => item.id === roomId);
  if (!room) return;

  chatFlow.room = room;
  chatFlow.step = 'guest';
  const nights = chatNights();
  const total = room.pricing
    ? Number(room.pricing.total)
    : Math.round(Number(room.rate_per_night) * nights * 100) / 100;

  chatGuestSaid(room.name);
  appendAiMessage(`${room.name} for ${nights} night${nights === 1 ? '' : 's'} — ${chatMoney(total)} total, payable at the front desk. Who should I put the reservation under?`);
  appendChatGuestCard();
  renderChatOptions([
    { label: 'Choose another room', action: 'rooms' },
    { label: 'Cancel booking', action: 'cancel' }
  ]);
}

function appendChatGuestCard() {
  const wrap = appendChatCard(`
    <form class="chat-card" novalidate>
      <p class="chat-card__title">Guest details</p>
      <label class="chat-card__field">Full name
        <input type="text" name="fullName" autocomplete="name" placeholder="Juan Dela Cruz" required />
      </label>
      <label class="chat-card__field">Mobile number
        <input type="tel" name="phone" autocomplete="tel" placeholder="+63 9XX XXX XXXX" required />
      </label>
      <label class="chat-card__field">Email <span>(optional)</span>
        <input type="email" name="email" autocomplete="email" placeholder="you@example.com" />
      </label>
      <label class="chat-card__consent">
        <input type="checkbox" name="consent" required />
        <span>I agree to the privacy notice and to these details being stored for my booking.</span>
      </label>
      <p class="chat-card__error" hidden></p>
      <button type="submit" class="chat-card__submit">Confirm reservation</button>
    </form>
  `);

  const form = wrap.querySelector('form');
  const button = form.querySelector('.chat-card__submit');

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const fullName = form.elements.fullName.value.trim();
    const phone = form.elements.phone.value.trim();
    const email = form.elements.email.value.trim();

    if (!form.elements.consent.checked) {
      setChatCardError(form, 'Please agree to the privacy notice before booking.');
      return;
    }
    if (!fullName) {
      setChatCardError(form, 'Please enter the guest name.');
      return;
    }
    if (!phone) {
      setChatCardError(form, 'Please enter a mobile number so the front desk can confirm.');
      return;
    }
    if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      setChatCardError(form, 'That email address does not look right.');
      return;
    }

    button.disabled = true;
    button.textContent = 'Booking…';
    chatGuestSaid(`${fullName} · ${phone}${email ? ' · ' + email : ''}`);

    // Capture the flow now: the guest could start a new flow while this request runs.
    const booking = {
      roomName: chatFlow.room.name,
      checkIn: chatFlow.checkIn,
      checkOut: chatFlow.checkOut,
      guests: chatFlow.guests
    };
    const typing = appendChatTyping();
    try {
      const res = await fetch(`${API_BASE}/api/reservations`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          guestName: fullName,
          guestPhone: phone,
          guestEmail: email || null,
          roomId: chatFlow.room.id,
          checkIn: booking.checkIn,
          checkOut: booking.checkOut,
          numGuests: booking.guests,
          notes: 'Booked through website chat',
          consent: true
        })
      });
      const data = await res.json().catch(() => ({}));
      typing.remove();

      if (!res.ok) {
        button.disabled = false;
        button.textContent = 'Confirm reservation';
        setChatCardError(form, data.error || 'The reservation could not be created. Please try again.');
        return;
      }

      const reservation = data.reservation || {};
      const reference = reservation.booking_reference || '';
      wrap.remove();
      appendAiMessage(`You are booked!${reference ? ' Your reference is ' + reference + '.' : ''} `
        + `${booking.roomName}, ${chatPrettyDate(booking.checkIn)} to ${chatPrettyDate(booking.checkOut)}, `
        + `${booking.guests} guest${booking.guests === 1 ? '' : 's'}. `
        + `Total ${chatMoney(reservation.total)}, payable at the front desk. `
        + (email ? `A confirmation was emailed to ${email}. ` : '')
        + `Keep the reference to view or cancel online.`);
      chatFlow = null;
      if (chatCurrentConversationId && chatSocket && typeof chatSocket.emit === 'function') {
        chatSocket.emit('link-booking', {
          conversationId: chatCurrentConversationId,
          reservationId: reservation.id,
          guestName: fullName,
          guestPhone: phone,
          guestEmail: email || null
        });
      }
      renderChatOptions([
        { label: 'Book another room', action: 'book' },
        { label: 'Ask another question', action: 'text', text: 'I have another question.' }
      ]);
    } catch (err) {
      typing.remove();
      button.disabled = false;
      button.textContent = 'Confirm reservation';
      setChatCardError(form, 'Could not reach the booking service. Please try again.');
    }
  });
}

function cancelChatBooking() {
  chatFlow = null;
  appendAiMessage('No problem — I have cancelled the booking. Ask me anything else, or tap Book a room when you are ready.');
  renderChatOptions(CHAT_DEFAULT_OPTIONS);
}

async function cancelChatBookingApi(reference) {
  const booking = chatLastBooking;
  const contact = chatLastContact;
  const ref = reference || (booking && booking.reference);
  if (!ref || !contact) {
    appendAiMessage('Please look up your booking first by sharing your reference and the email or phone you used.');
    return;
  }
  if (!window.confirm('Cancel this booking?')) return;
  const typing = appendChatTyping();
  try {
    const res = await fetch(`${API_BASE}/api/reservations/${encodeURIComponent(ref)}/cancel`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ contact })
    });
    const data = await res.json().catch(() => ({}));
    typing.remove();
    if (!res.ok) {
      appendAiMessage(data.error || 'The booking could not be cancelled. Please try again or call the front desk.');
      return;
    }
    const b = (data.booking) || booking;
    appendAiMessage(`Your booking ${b.reference || ref} is now cancelled. If a deposit was paid, the front desk will help with any refund.`);
    chatLastBooking = null;
    renderChatOptions(CHAT_DEFAULT_OPTIONS);
  } catch (err) {
    typing.remove();
    appendAiMessage('Could not reach the booking service. Please try again.');
  }
}

function appendUserMessage(text) {
  const container = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message staff';
  div.innerHTML = `
    <div class="message-bubble">${escapeHtml(text)}</div>
    <div class="message-time">You</div>
  `;
  container.appendChild(div);
  scrollMessages();
}

function appendAiMessage(text) {
  const container = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message ai';
  div.innerHTML = `
    <div class="message-avatar">AI</div>
    <div class="message-bubble">${escapeHtml(text)}</div>
    <div class="message-time">Just now</div>
  `;
  container.appendChild(div);
  scrollMessages();
}

function appendSystemMessage(text) {
  const container = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message ai';
  div.innerHTML = `
    <div class="message-bubble" style="font-size:0.8rem; color:var(--muted); font-style:italic">${escapeHtml(text)}</div>
  `;
  container.appendChild(div);
  scrollMessages();
}

function renderHistory(messages) {
  const container = document.getElementById('chat-messages');
  container.innerHTML = '';
  messages.forEach(msg => appendHistoryMessage(msg));
  scrollMessages();
}

/** First join: draw the stored conversation, or greet a brand new one. */
function renderChatHistory(messages) {
  renderHistory(messages);
  messages.forEach(msg => rememberChatMessage(msg.id));
  if (!messages.length) {
    appendAiMessage(CHAT_WELCOME);
  }
}

/** Reconnect: add only messages this page has not drawn yet. */
function appendMissedChatMessages(messages) {
  messages
    .filter(msg => !chatSeenMessageIds.has(msg.id) && msg.sender_type !== 'guest')
    .forEach(msg => appendHistoryMessage(msg));
  messages.forEach(msg => rememberChatMessage(msg.id));
  scrollMessages();
}

/**
 * MySQL returns snake_case columns, so read both spellings: the socket sends
 * camelCase for live messages while history rows come straight from the table.
 */
function appendHistoryMessage(msg) {
  const senderType = msg.senderType || msg.sender_type;
  const senderName = msg.senderName || msg.sender_name;
  const metadata = msg.metadata || msg.metadata_json || null;
  if (senderType === 'guest') {
    appendUserMessageHtml(msg.message);
  } else if (senderType === 'ai') {
    let payloads = null;
    if (metadata) {
      try { payloads = typeof metadata === 'string' ? JSON.parse(metadata) : metadata; } catch (e) { payloads = null; }
    }
    if (Array.isArray(payloads) && payloads.length) {
      renderTypedChatMessages(payloads, true);
    } else {
      appendAiMessageHtml(msg.message);
    }
  } else {
    appendStaffMessageHtml(senderName || 'Staff', msg.message);
  }
}

function appendUserMessageHtml(text) {
  const container = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message staff';
  div.innerHTML = `<div class="message-bubble">${escapeHtml(text)}</div><div class="message-time">You</div>`;
  container.appendChild(div);
}

function appendAiMessageHtml(text) {
  const container = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message ai';
  div.innerHTML = `<div class="message-avatar">AI</div><div class="message-bubble">${escapeHtml(text)}</div><div class="message-time">Just now</div>`;
  container.appendChild(div);
}

function appendStaffMessageHtml(sender, text) {
  const container = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message ai';
  div.innerHTML = `<div class="message-avatar">${escapeHtml(sender)}</div><div class="message-bubble">${escapeHtml(text)}</div><div class="message-time">Staff</div>`;
  container.appendChild(div);
}

function renderTypedChatMessages(payloads, history) {
  const append = history ? appendAiMessageHtml : appendAiMessage;
  (payloads || []).forEach((p) => {
    if (!p || typeof p !== 'object') return;
    if (p.type === 'text' && p.text) {
      if (history) appendAiMessageHtml(p.text); else appendAiMessage(p.text);
    } else if (p.type === 'quick_replies') {
      if (p.text) { if (history) appendAiMessageHtml(p.text); else appendAiMessage(p.text); }
      if (Array.isArray(p.options) && p.options.length) {
        renderChatOptions(p.options.map((o) => ({
          label: o.label,
          action: o.action || 'text',
          text: o.text || o.payload || null,
          meta: o.meta || null
        })));
      }
    } else if (p.type === 'handoff') {
      if (history) appendAiMessageHtml(p.text); else appendAiMessage(p.text);
    } else if (p.text) {
      if (history) appendAiMessageHtml(p.text); else appendAiMessage(p.text);
    }
  });
  if (!history) scrollMessages();
}

function scrollMessages() {
  const container = document.getElementById('chat-messages');
  if (container) container.scrollTop = container.scrollHeight;
}

function updateBadge() {
  const badge = document.getElementById('chat-badge');
  if (chatUnread > 0) {
    badge.textContent = chatUnread > 9 ? '9+' : chatUnread;
    badge.style.display = 'flex';
  } else {
    badge.style.display = 'none';
  }
}

/* ── Field-level error helpers ────────────────────────────────────── */

function setFieldError(inputId, message) {
  const input = document.getElementById(inputId);
  const msg = document.getElementById('booking-msg');
  if (input) {
    input.setAttribute('aria-invalid', 'true');
    input.classList.add('input-error');
  }
  if (msg && message) {
    msg.textContent = message;
    msg.className = 'form-msg error';
    msg.style.display = 'block';
    msg.focus({ preventScroll: true });
  }
}

function clearFieldErrors() {
  document.querySelectorAll('#booking-form input, #booking-form select, #booking-form textarea').forEach(el => {
    el.removeAttribute('aria-invalid');
    el.classList.remove('input-error');
  });
  const msg = document.getElementById('booking-msg');
  if (msg) {
    msg.style.display = 'none';
    msg.className = 'form-msg';
  }
}

/* ── Booking Experience ───────────────────────────────────────────── */

/** Fill the dialog's photo banner with the selected room, or hide it when there is none. */
function showRoomBanner(roomId) {
  const room = rooms.find(r => r.id === roomId);
  if (!room) {
    hideRoomBanner();
    return;
  }

  const url = roomImageUrl(room.imagePath);

  els.roomBanner.classList.add('is-visible');
  els.roomBanner.classList.toggle('has-photo', !!url);
  els.roomBannerImg.hidden = !url;
  els.roomBannerEmpty.hidden = !!url;

  if (url) {
    els.roomBannerImg.src = url;
    els.roomBannerImg.alt = `${room.name} at Sergi's Beach Resort`;
  } else {
    els.roomBannerImg.removeAttribute('src');
    els.roomBannerImg.alt = '';
  }

  els.roomBannerType.textContent = room.type || room.tag || 'Room';
  els.roomBannerName.textContent = room.name;
  els.roomBannerRate.textContent = formatMoney(room.rate_per_night);
}

function hideRoomBanner() {
  els.roomBanner.classList.remove('is-visible', 'has-photo');
  els.roomBannerImg.hidden = true;
  els.roomBannerImg.removeAttribute('src');
  els.roomBannerImg.alt = '';
}

function initBooking() {
  const form = els.bookingForm;
  const modal = els.bookingModal;
  const backdrop = els.bookingBackdrop;
  const closeBtn = els.bookingClose;
  const msg = els.bookingMsg;
  const submitBtn = els.bookingSubmit;

  const todayIso = () => toIsoDate(new Date());
  const checkInField = createDateField({ inputId: 'check-in', pickerId: 'check-in-picker', errorId: 'check-in-error' });
  const checkOutField = createDateField({ inputId: 'check-out', pickerId: 'check-out-picker', errorId: 'check-out-error' });
  const checkInTimeInput = document.getElementById('check-in-time');
  const checkOutTimeInput = document.getElementById('check-out-time');

  const setCheckoutMin = () => {
    if (checkOutField) checkOutField.picker.min = checkInField?.getIso() || todayIso();
  };

  const validateDateOrder = () => {
    const inIso = checkInField?.getIso() || '';
    const outIso = checkOutField?.getIso() || '';
    if (inIso && outIso && outIso <= inIso) {
      checkOutField.setError('Check-out must be after check-in.');
      return false;
    }
    return true;
  };

  if (checkInField) checkInField.picker.min = todayIso();
  if (checkOutField) checkOutField.picker.min = todayIso();

  // Open modal with optional preselected room and pre-filled dates
  window.openBookingModal = (preselectRoomId = null, triggerEl = null, prefill = null) => {
    resetBookingState();
    bookingTrigger = triggerEl || null;
    if (preselectRoomId) {
      selectedRoomId = preselectRoomId;
      const localRoom = rooms.find(r => r.id === preselectRoomId);
      if (localRoom) selectedRoomName = localRoom.name;
      showRoomBanner(preselectRoomId);
    }
    modal.classList.add('open');
    document.body.style.overflow = 'hidden';
    msg.style.display = 'none';
    msg.className = 'form-msg';
    clearFieldErrors();
    form.reset();
    els.numGuestsInput.value = '2';
    showPanel('panel-dates');
    updateSteps(0);

    checkInField?.setIso(prefill?.checkIn || '');
    checkOutField?.setIso(prefill?.checkOut || '');
    setCheckoutMin();
    if (checkInTimeInput) {
      checkInTimeInput.value = normalizeClockInput(prefill?.checkInTime) || standardTimes.checkInTime;
    }
    if (checkOutTimeInput) {
      checkOutTimeInput.value = normalizeClockInput(prefill?.checkOutTime) || standardTimes.checkOutTime;
    }
    if (prefill?.guests) els.numGuestsInput.value = String(prefill.guests);

    // Move focus into modal for accessibility
    const focusEl = modal.querySelector('[autofocus], button, input') || closeBtn;
    if (focusEl) focusEl.focus();

    if (prefill && prefill.autoCheck) els.btnCheckAvailability.click();
  };

  const closeBookingModal = () => {
    modal.classList.remove('open');
    document.body.style.overflow = '';
    // A confirmation stays on screen until the guest dismisses it, so restore
    // the form here rather than on a timer that could hide the reference.
    form.style.display = 'block';
    els.bookingSuccess.style.display = 'none';
    // Return focus to trigger
    if (bookingTrigger) {
      bookingTrigger.focus();
      bookingTrigger = null;
    }
  };

  closeBtn.addEventListener('click', closeBookingModal);
  backdrop.addEventListener('click', closeBookingModal);

  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && modal.classList.contains('open')) closeBookingModal();
  });

  // Validate each date as the guest leaves it, including the order across fields.
  if (checkInField && checkOutField) {
    checkInField.input.addEventListener('input', setCheckoutMin);
    checkInField.input.addEventListener('blur', () => {
      validateDateField(checkInField, 'check-in');
      setCheckoutMin();
      if (checkOutField.input.value.trim()) validateDateOrder();
    });
    checkOutField.input.addEventListener('blur', () => {
      validateDateField(checkOutField, 'check-out');
      validateDateOrder();
    });
  }

  // Check availability
  els.btnCheckAvailability.addEventListener('click', async () => {
    numGuests = parseInt(els.numGuestsInput.value, 10) || 1;

    clearFieldErrors();

    const inIso = checkInField ? validateDateField(checkInField, 'check-in', { required: true }) : '';
    const outIso = checkOutField ? validateDateField(checkOutField, 'check-out', { required: true }) : '';
    if (!inIso) {
      checkInField?.input.focus();
      return;
    }
    if (!outIso) {
      checkOutField?.input.focus();
      return;
    }
    if (!validateDateOrder()) {
      checkOutField.input.focus();
      return;
    }

    const inTime = normalizeClockInput(checkInTimeInput?.value);
    const outTime = normalizeClockInput(checkOutTimeInput?.value);
    if (!inTime || !outTime) {
      showMsg(msg, 'Choose your arrival and departure times.', 'error');
      (inTime ? checkOutTimeInput : checkInTimeInput)?.focus();
      return;
    }

    checkInDate = inIso;
    checkOutDate = outIso;
    checkInTime = inTime;
    checkOutTime = outTime;

    if (numGuests < 1 || numGuests > 14) {
      setFieldError('num-guests', 'Number of guests must be between 1 and 14.');
      return;
    }

    // Disable button and show loading
    const btn = els.btnCheckAvailability;
    const originalText = btn.textContent;
    btn.disabled = true;
    btn.innerHTML = '<span class="btn-loading" aria-hidden="true"></span> Checking…';

    try {
      const res = await fetch(`${API_BASE}/api/rooms?checkIn=${encodeURIComponent(checkInDate)}&checkOut=${encodeURIComponent(checkOutDate)}&checkInTime=${encodeURIComponent(checkInTime)}&checkOutTime=${encodeURIComponent(checkOutTime)}&guests=${encodeURIComponent(numGuests)}`, {
        headers: { 'Accept': 'application/json' }
      });

      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        throw new Error(err.error || 'Unable to check availability. Please try again.');
      }

      const data = await res.json();
      const availableRooms = data.rooms || [];

      renderRoomOptions(availableRooms);

      if (availableRooms.length === 0) {
        showMsg(msg, `No rooms are available for ${numGuests} guest${numGuests === 1 ? '' : 's'} on those dates. Please try different dates.`, 'error');
        els.availabilityResults.style.display = 'none';
      } else {
        els.availabilityResults.style.display = 'block';
        showPanel('panel-rooms');
        updateSteps(1);
        // If a room was preselected and still available, select it using API data
        if (selectedRoomId && availableRooms.some(r => r.id === selectedRoomId)) {
          const apiRoom = availableRooms.find(r => r.id === selectedRoomId);
          selectRoom(apiRoom.id, apiRoom.name, Number(apiRoom.rate_per_night), apiRoom.pricing);
        } else if (selectedRoomId) {
          // The room picked from its card is taken for these dates — ask for another.
          selectedRoomId = null;
          selectedRoomRate = null;
          selectedRoomName = null;
          hideRoomBanner();
          els.btnContinueDetails.disabled = true;
        }
      }
    } catch (err) {
      showMsg(msg, err.message, 'error');
      els.availabilityResults.style.display = 'none';
    } finally {
      btn.disabled = false;
      btn.textContent = originalText;
    }
  });

  // Render available room options (uses API data — source of truth for pricing and booking)
  function renderRoomOptions(available) {
    const container = els.roomOptions;
    container.innerHTML = '';

    available.forEach(room => {
      const pricing = room.pricing || null;
      const nightly = pricing ? Number(pricing.effectiveNightly) : Number(room.rate_per_night);
      const computedNights = pricing
        ? pricing.nights
        : (new Date(checkOutDate) - new Date(checkInDate)) / (1000 * 60 * 60 * 24);
      const total = pricing ? Number(pricing.total) : Math.round(nightly * computedNights * 100) / 100;
      const isSelected = selectedRoomId === room.id;

      const localRoom = rooms.find(r => r.id === room.id);
      const displayName = localRoom ? localRoom.name : room.name;
      const displayCapacity = localRoom ? localRoom.capacityDisplay : `Up to ${room.capacity} Guests`;
      const displayBeds = localRoom ? localRoom.beds : '';
      const displayHighlights = localRoom ? localRoom.highlights : '';

      const el = document.createElement('div');
      el.dataset.roomId = String(room.id);
      el.className = `room-option${isSelected ? ' selected' : ''}`;
      const seasonalLabel = (pricing && pricing.seasonalLabel) ? pricing.seasonalLabel : null;
      const seasonalAdjustment = (pricing && typeof pricing.seasonalAdjustment === 'number') ? pricing.seasonalAdjustment : 0;
      const seasonalBadge = seasonalLabel
        ? `<span class="seasonal-badge ${seasonalAdjustment > 0 ? 'seasonal-badge--peak' : 'seasonal-badge--promo'}">${escapeHtml(seasonalLabel)}${seasonalAdjustment !== 0 ? ` (${seasonalAdjustment > 0 ? '+' : ''}${formatMoney(seasonalAdjustment)})` : ''}</span>`
        : '';
      el.innerHTML = `
        <div class="room-option-header">
          <span class="room-option__mark" aria-hidden="true"></span>
          <h5>${escapeHtml(displayName)}</h5>
          <span class="opt-rate">${formatMoney(nightly)} / night</span>
          ${seasonalBadge}
        </div>
        ${displayHighlights ? `<p>${escapeHtml(displayHighlights)}</p>` : ''}
        <div class="room-option-meta" style="margin-top:0.5rem;">
          <span aria-hidden="true">${displayCapacity}</span>
          <span aria-hidden="true">•</span>
          <span>${computedNights} night${computedNights !== 1 ? 's' : ''}</span>
          <span aria-hidden="true">•</span>
          <span>Estimated total: <strong class="price-value">${formatMoney(total)}</strong></span>
        </div>
        ${displayBeds ? `<div style="margin-top:0.4rem; font-size:0.82rem; color:var(--body-text);"><strong>Bed config:</strong> ${escapeHtml(displayBeds)}</div>` : ''}
      `;
      el.addEventListener('click', () => selectRoom(room.id, room.name, nightly, pricing));
      container.appendChild(el);
    });
  }

  // Select a room — uses API data (source of truth) for pricing and booking
  function selectRoom(roomId, roomName, ratePerNight, pricing = null) {
    selectedRoomId = roomId;
    selectedRoomRate = ratePerNight;
    selectedRoomPricing = pricing;
    selectedRoomName = roomName;
    showRoomBanner(roomId);

    nights = pricing ? pricing.nights
      : (new Date(checkOutDate) - new Date(checkInDate)) / (1000 * 60 * 60 * 24);
    estimatedTotal = pricing ? Number(pricing.total)
      : Math.round(selectedRoomRate * nights * 100) / 100;

    // Highlight the selected room option in the list
    document.querySelectorAll('.room-option').forEach(el => {
      el.classList.toggle('selected', el.dataset.roomId === String(roomId));
    });

    els.btnContinueDetails.disabled = false;
  }

  els.btnContinueDetails.addEventListener('click', () => {
    if (!selectedRoomId) {
      showMsg(msg, 'Please select a room.', 'error');
      return;
    }
    showPanel('panel-details');
    updateSteps(2);
    updateSummary();
    showDepositModal();
  });

  els.btnChangeDates.addEventListener('click', () => {
    showPanel('panel-dates');
    updateSteps(0);
  });

  els.btnChangeRoom.addEventListener('click', () => {
    showPanel('panel-rooms');
    updateSteps(1);
  });

  // Form submission
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    if (bookingSubmitting) return;

    clearFieldErrors();

    const guestName = document.getElementById('guest-name').value.trim();
    const guestEmail = document.getElementById('guest-email').value.trim();
    const guestPhone = document.getElementById('guest-phone').value.trim();
    const notes = document.getElementById('booking-notes').value.trim() || null;
    const consent = document.getElementById('guest-consent');
    const depositAmount = document.getElementById('deposit-amount').value.trim();
    const depositMethod = document.getElementById('deposit-method').value;
    const depositType = document.getElementById('deposit-type')?.value || 'DOWN_PAYMENT';
    const depositReference = document.getElementById('deposit-reference').value.trim();
    const depositProofInput = document.getElementById('deposit-proof');
    const depositProofFile = depositProofInput && depositProofInput.files ? depositProofInput.files[0] : null;

    let hasError = false;

    if (consent && !consent.checked) {
      showMsg(msg, 'Please agree to the privacy notice so we can store your booking details.', 'error');
      hasError = true;
    }
    if (!guestName) { setFieldError('guest-name', 'Full name is required.'); hasError = true; }
    if (!guestEmail) { setFieldError('guest-email', 'Email address is required.'); hasError = true; }
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(guestEmail)) { setFieldError('guest-email', 'Please enter a valid email address.'); hasError = true; }
    if (!guestPhone) { setFieldError('guest-phone', 'Phone number is required.'); hasError = true; }
    if (!selectedRoomId) { showMsg(msg, 'Please select a room.', 'error'); hasError = true; }
    if (!checkInDate || !checkOutDate) { showMsg(msg, 'Please choose check-in and check-out dates.', 'error'); hasError = true; }
    if (new Date(checkOutDate) <= new Date(checkInDate)) { setFieldError('check-out', 'Check-out must be after check-in.'); hasError = true; }

    // The deposit block is optional, but once any part is filled in the claim
    // needs all three so the front desk can verify it.
    if (depositAmount) {
      if (!(Number(depositAmount) > 0)) {
        showMsg(msg, 'Enter a deposit amount greater than zero.', 'error'); hasError = true;
      } else if (!depositMethod) {
        showMsg(msg, 'Choose how you paid the deposit.', 'error'); hasError = true;
      } else if (!depositReference) {
        showMsg(msg, 'Enter the deposit reference number.', 'error'); hasError = true;
      }
    } else if (depositMethod || depositReference || depositProofFile) {
      showMsg(msg, 'Enter the deposit amount, or clear the deposit fields.', 'error'); hasError = true;
    }

    // A receipt photo needs a deposit claim to attach to.
    if (depositProofFile && !depositAmount) {
      showMsg(msg, 'Enter the deposit details, or clear the receipt photo.', 'error'); hasError = true;
    }
    if (depositProofFile && depositProofFile.size > MAX_PROOF_BYTES) {
      showMsg(msg, 'That photo is over 1 MB. Please choose a smaller image.', 'error'); hasError = true;
    }

    if (hasError) return;

    const payload = {
      guestName,
      guestPhone,
      guestEmail,
      roomId: selectedRoomId,
      checkIn: checkInDate,
      checkOut: checkOutDate,
      checkInTime: checkInTime || normalizeClockInput(checkInTimeInput?.value) || standardTimes.checkInTime,
      checkOutTime: checkOutTime || normalizeClockInput(checkOutTimeInput?.value) || standardTimes.checkOutTime,
      numGuests: parseInt(numGuests, 10),
      notes,
      consent: true
    };
    if (depositAmount) {
      payload.depositAmount = Number(depositAmount);
      payload.depositMethod = depositMethod;
      payload.depositType = depositType;
      if (depositType === 'INSTALLMENT') {
        const termEl = document.getElementById('deposit-term');
        payload.depositTerm = termEl ? Number(termEl.value) : 3;
      }
      payload.depositReference = depositReference;
      if (depositProofFile) {
        try {
          payload.depositProof = await readAsDataUrl(depositProofFile);
        } catch (err) {
          showMsg(msg, 'That photo could not be read. Try another image.', 'error');
          bookingSubmitting = false;
          submitBtn.disabled = false;
          submitBtn.innerHTML = 'Submit booking request';
          return;
        }
      }
    }

    bookingSubmitting = true;
    submitBtn.disabled = true;
    submitBtn.innerHTML = '<span class="btn-loading" aria-hidden="true"></span> Submitting…';
    msg.style.display = 'none';

    try {
      const res = await fetch(`${API_BASE}/api/reservations`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });

      const data = await res.json();

      if (!res.ok) {
        throw new Error(data.error || 'Booking request failed. Please try again.');
      }

      // Success — the reference comes from the API; never fabricate a confirmation number.
      const reference = (data.reservation && data.reservation.booking_reference) || '';
      form.reset();
      form.style.display = 'none';
      els.bookingSuccess.style.display = 'block';
      showBookingSuccess(reference, guestEmail);
      showToast(`Booking request received${reference ? ' — ' + reference : ''}. Check your email.`, 'success');
      // Leave the reference visible until the guest closes the dialog. The form
      // and state are reset by openBookingModal() on the next visit.
      bookingSubmitting = false;
      submitBtn.disabled = false;
      submitBtn.textContent = 'Submit booking request';
    } catch (err) {
      showMsg(msg, err.message, 'error');
    } finally {
      bookingSubmitting = false;
      submitBtn.disabled = false;
      submitBtn.textContent = 'Submit booking request';
    }
  });
}

/**
 * Falls back to the lookup page without a prefilled code when the API response
 * is missing a reference, rather than showing a blank confirmation.
 */
function showBookingSuccess(reference, email) {
  const refEl = document.querySelector('[data-booking-reference]');
  const noteEl = document.querySelector('[data-booking-email-note]');
  const manageLink = document.querySelector('[data-booking-manage]');
  const printLink = document.querySelector('[data-booking-print]');

  if (refEl) {
    refEl.textContent = reference || 'Sent by email';
  }
  if (noteEl) {
    noteEl.textContent = email
      ? `A confirmation was emailed to ${email}. Use the reference above to view, print or cancel your booking.`
      : 'Give this reference to the front desk when you arrive.';
  }
  const target = reference
    ? `booking.html?ref=${encodeURIComponent(reference)}`
    : 'booking.html';
  if (manageLink) {
    manageLink.href = target;
    manageLink.dataset.bookingRef = reference || '';
    manageLink.dataset.bookingEmail = email || '';
  }
  if (printLink) {
    printLink.href = target + (target.includes('?') ? '&' : '?') + 'print=1';
    printLink.dataset.bookingRef = reference || '';
    printLink.dataset.bookingEmail = email || '';
  }
}

function resetBookingState() {
  selectedRoomId = null;
  selectedRoomRate = null;
  selectedRoomPricing = null;
  selectedRoomName = null;
  checkInDate = '';
  checkOutDate = '';
  checkInTime = '';
  checkOutTime = '';
  numGuests = 2;
  estimatedTotal = 0;
  nights = 0;
  els.btnContinueDetails.disabled = true;
  els.availabilityResults.style.display = 'none';
  hideRoomBanner();
}

function showPanel(panelId) {
  [els.panelDates, els.panelRooms, els.panelDetails].forEach(p => {
    p.style.display = (p.id === panelId) ? 'block' : 'none';
  });
}

function updateSteps(activeIndex) {
  document.querySelectorAll('.booking-step').forEach((step, idx) => {
    step.classList.toggle('active', idx === activeIndex);
    if (idx < activeIndex) step.classList.add('completed');
    else step.classList.remove('completed');
  });
}

function updateSummary() {
  const computedNights = selectedRoomPricing
    ? selectedRoomPricing.nights
    : (new Date(checkOutDate) - new Date(checkInDate)) / (1000 * 60 * 60 * 24);
  estimatedTotal = selectedRoomPricing
    ? Number(selectedRoomPricing.total)
    : Math.round(selectedRoomRate * computedNights * 100) / 100;

  const formatDate = (d) => new Date(d).toLocaleDateString('en-PH', { weekday: 'short', month: 'short', day: 'numeric' });

  const timeSuffix = (time) => (time ? ` · ${time}` : '');
  els.summaryCheckin.textContent = formatDate(checkInDate) + timeSuffix(checkInTime);
  els.summaryCheckout.textContent = formatDate(checkOutDate) + timeSuffix(checkOutTime);
  els.summaryNights.textContent = `${computedNights} night${computedNights !== 1 ? 's' : ''}`;
  els.summaryGuests.textContent = `${numGuests} guest${numGuests !== 1 ? 's' : ''}`;
  els.summaryRoom.textContent = selectedRoomName || '—';
  const summaryService = document.getElementById('summary-service');
  const summaryTax = document.getElementById('summary-tax');
  const summarySeasonal = document.getElementById('summary-seasonal');
  const summarySeasonalRow = document.getElementById('summary-seasonal-row');
  if (summaryService) {
    summaryService.textContent = selectedRoomPricing
      ? formatMoney(selectedRoomPricing.serviceCharge)
      : '—';
  }
  if (summaryTax) {
    summaryTax.textContent = selectedRoomPricing
      ? formatMoney(selectedRoomPricing.tax)
      : '—';
  }
  if (summarySeasonal) {
    const adj = selectedRoomPricing && typeof selectedRoomPricing.seasonalAdjustment === 'number'
      ? Number(selectedRoomPricing.seasonalAdjustment) : 0;
    summarySeasonal.textContent = selectedRoomPricing ? formatMoney(adj) : '—';
    if (summarySeasonalRow) {
      summarySeasonalRow.style.display = (selectedRoomPricing && adj !== 0) ? '' : 'none';
    }
  }
  els.summaryTotal.textContent = formatMoney(estimatedTotal);
  const requiredDeposit = Math.round(estimatedTotal * 0.5 * 100) / 100;
  const summaryDeposit = document.getElementById('summary-deposit');
  if (summaryDeposit) summaryDeposit.textContent = formatMoney(requiredDeposit);
  const summaryBalance = document.getElementById('summary-balance');
  if (summaryBalance) summaryBalance.textContent = formatMoney(estimatedTotal - requiredDeposit);
  const summaryPlan = document.getElementById('summary-plan');
  if (summaryPlan) {
    const adj = selectedRoomPricing && typeof selectedRoomPricing.seasonalAdjustment === 'number'
      ? Number(selectedRoomPricing.seasonalAdjustment) : 0;
    const seasonalNote = adj !== 0
      ? ` Subtotal already includes the seasonal rate adjustment (${adj > 0 ? '+' : ''}${formatMoney(adj)}).`
      : '';
    summaryPlan.textContent = `Installment plan: 50% downpayment now to hold the room, balance due at the resort.${seasonalNote}`;
  }
  if (typeof refreshDepositAmount === 'function') {
    refreshDepositAmount();
  }
}

function showDepositModal() {
  const modal = document.getElementById('deposit-modal');
  if (!modal) return;
  const requiredDeposit = Math.round(estimatedTotal * 0.5 * 100) / 100;
  const totalEl = document.getElementById('deposit-total');
  const amountEl = document.getElementById('deposit-amount-display');
  const seasonalEl = document.getElementById('deposit-seasonal');
  const seasonalRow = document.getElementById('deposit-seasonal-row');
  if (totalEl) totalEl.textContent = formatMoney(estimatedTotal);
  if (amountEl) amountEl.textContent = formatMoney(requiredDeposit);
  if (seasonalEl) {
    const adj = selectedRoomPricing && typeof selectedRoomPricing.seasonalAdjustment === 'number'
      ? Number(selectedRoomPricing.seasonalAdjustment) : 0;
    seasonalEl.textContent = formatMoney(adj);
    if (seasonalRow) seasonalRow.style.display = adj !== 0 ? '' : 'none';
  }
  modal.classList.add('open');
  modal.setAttribute('aria-hidden', 'false');
  document.body.style.overflow = 'hidden';
}

function closeDepositModal() {
  const modal = document.getElementById('deposit-modal');
  if (!modal) return;
  modal.classList.remove('open');
  modal.setAttribute('aria-hidden', 'true');
  if (!document.getElementById('booking-modal')?.classList.contains('open')) {
    document.body.style.overflow = '';
  }
}

function showMsg(el, text, type) {
  el.textContent = text;
  el.className = `form-msg ${type}`;
  el.style.display = 'block';
  el.focus({ preventScroll: true });
}

/* ── Helpers ───────────────────────────────────────────────────────── */

function formatMoney(amount) {
  return '₱' + Number(amount || 0).toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function escapeHtml(text) {
  if (!text) return '';
  const div = document.createElement('div');
  div.textContent = text;
  return div.innerHTML;
}

const STAR_FILLED = '<svg class="star-icon star-filled" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z"/></svg>';
const STAR_EMPTY = '<svg class="star-icon star-empty" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z" fill="none" stroke="currentColor" stroke-width="2"/></svg>';

function renderStars(ratingOutOf10) {
  const starsOutOf5 = Math.round(ratingOutOf10 / 2);
  let html = '';
  for (let i = 0; i < 5; i++) {
    html += i < starsOutOf5 ? STAR_FILLED : STAR_EMPTY;
  }
  return html;
}

/* ── Installment plan toggle in the booking deposit box ─────────────── */
(function () {
  const typeEl = document.getElementById('deposit-type');
  const termGroup = document.getElementById('deposit-term-group');
  const termEl = document.getElementById('deposit-term');
  const monthlyEl = document.getElementById('deposit-monthly');
  const amountEl = document.getElementById('deposit-amount');
  if (!typeEl) return;

  function updatePlan() {
    const isInstallment = typeEl.value === 'INSTALLMENT';
    if (termGroup) termGroup.hidden = !isInstallment;
    if (!monthlyEl) return;
    if (!isInstallment) {
      monthlyEl.hidden = true;
      monthlyEl.textContent = '';
      return;
    }
    const term = termEl ? Number(termEl.value) || 3 : 3;
    const amount = amountEl ? Number(amountEl.value) : 0;
    if (amount > 0 && term > 0) {
      const monthly = Math.round((amount / term) * 100) / 100;
      monthlyEl.textContent = `Monthly installment: ₱${monthly.toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} over ${term} months.`;
      monthlyEl.hidden = false;
    } else {
      monthlyEl.hidden = true;
    }
  }

  typeEl.addEventListener('change', updatePlan);
  if (termEl) termEl.addEventListener('change', updatePlan);
  if (amountEl) amountEl.addEventListener('input', updatePlan);
  updatePlan();
})();

function refreshDepositAmount() {
  const typeEl = document.getElementById('deposit-type');
  const termEl = document.getElementById('deposit-term');
  const amountEl = document.getElementById('deposit-amount');
  const monthlyEl = document.getElementById('deposit-monthly');
  const termGroup = document.getElementById('deposit-term-group');
  if (!typeEl || !amountEl) return;
  const total = Number(estimatedTotal) || 0;
  const requiredDeposit = Math.round(total * 0.5 * 100) / 100;
  const isInstallment = typeEl.value === 'INSTALLMENT';
  const isDown = typeEl.value === 'DOWN_PAYMENT';
  if (termGroup) termGroup.hidden = !isInstallment;
  if (isDown) {
    amountEl.value = requiredDeposit.toFixed(2);
    amountEl.readOnly = true;
  } else if (isInstallment) {
    const term = termEl ? (Number(termEl.value) || 3) : 3;
    const monthly = Math.round((total / term) * 100) / 100;
    amountEl.value = monthly.toFixed(2);
    amountEl.readOnly = true;
    if (monthlyEl) {
      monthlyEl.textContent = `Monthly installment: ₱${monthly.toLocaleString('en-PH', { minimumFractionDigits: 2, maximumFractionDigits: 2 })} over ${term} months.`;
      monthlyEl.hidden = false;
    }
  } else {
    amountEl.readOnly = false;
    if (monthlyEl) { monthlyEl.hidden = true; monthlyEl.textContent = ''; }
  }
}

(function () {
  const typeEl = document.getElementById('deposit-type');
  const termEl = document.getElementById('deposit-term');
  const amountEl = document.getElementById('deposit-amount');
  if (!typeEl) return;
  typeEl.addEventListener('change', refreshDepositAmount);
  if (termEl) termEl.addEventListener('change', refreshDepositAmount);
  if (amountEl) amountEl.addEventListener('input', function () { /* keep manual edits for non-locked types */ });
  refreshDepositAmount();
})();
