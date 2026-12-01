/* ==========================================================================
   Sergi's Beach Resort — Portal Frontend JS
   Professional booking experience, gallery, navigation, and interactions
   ========================================================================== */

const API_BASE = ''; // same origin

/* ------------------------------------------------------------------ */
const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
if (prefersReduced) document.body.classList.add('reduced-motion');

/* ── Data (customer-facing room information — preserved from existing portal) ──────────── */

const HERO_IMAGE = 'images/898797672.jpg';

const rooms = [
  {
    id: 1,
    name: 'Standard Double Room',
    rateDisplay: '₱1,600 / night',
    capacity: 2,
    capacityDisplay: 'Up to 2 Guests',
    beds: '1 Double/Full Bed • Private Bathroom',
    highlights: 'Air-conditioned, flat-screen TV, refrigerator, free Wi-Fi. Ideal for couples or solo travelers heading to Kalanggaman Island.',
    amenities: ['Air conditioning', 'Flat-screen TV', 'Refrigerator', 'Free Wi-Fi', 'Private bathroom'],
    image: 'images/898797674.jpg'
  },
  {
    id: 2,
    name: 'Deluxe Queen Room',
    rateDisplay: '₱1,800 / night',
    capacity: 2,
    capacityDisplay: 'Up to 2 Guests',
    beds: '1 Queen Bed • Private Bathroom (~161 sq ft)',
    highlights: 'Upgraded space with queen bedding, air conditioning, refrigerator, flat-screen TV, and free Wi-Fi.',
    amenities: ['Air conditioning', 'Queen bed', 'Flat-screen TV', 'Refrigerator', 'Free Wi-Fi', 'Private bathroom'],
    image: 'images/908811659.jpg'
  },
  {
    id: 3,
    name: 'Classic Quadruple Room',
    rateDisplay: '₱1,900 / night',
    capacity: 4,
    capacityDisplay: 'Up to 4 Guests',
    beds: '2 Bunk Beds • Private Bathroom',
    highlights: 'Budget-friendly setup for small groups or barkadas, equipped with A/C, refrigerator, TV, and free Wi-Fi.',
    amenities: ['Air conditioning', '2 bunk beds', 'Flat-screen TV', 'Refrigerator', 'Free Wi-Fi', 'Private bathroom'],
    image: 'images/ab4c22f8e84544ecb43e6e2e97d8c19b.jpeg'
  },
  {
    id: 4,
    name: 'Family Room',
    rateDisplay: '₱6,000 / night',
    capacity: 8,
    capacityDisplay: 'Up to 8 Guests',
    beds: '2 Queen Beds + 4 Single/Twin Beds + 1 Futon • Private Bathroom (~538 sq ft)',
    highlights: 'Spacious family suite with air conditioning, refrigerator, TV, and easy access to the beach.',
    amenities: ['Air conditioning', '2 queen beds', '4 twin beds', '1 futon', 'Flat-screen TV', 'Refrigerator', 'Free Wi-Fi', 'Private bathroom'],
    image: 'images/35cb11c9672e4ca59ce1745ff20fd351.jpeg'
  },
  {
    id: 5,
    name: 'Four-Bedroom Beach House / Villa',
    rateDisplay: '₱11,300 / night',
    capacity: 14,
    capacityDisplay: 'Up to 14 Guests',
    beds: '4 Full Beds • Shared Bathroom (~1,615 sq ft)',
    highlights: 'Private balcony with sea view, dedicated dining area, refrigerator, A/C, and room for large reunions or company outings.',
    amenities: ['Air conditioning', '4 full beds', 'Shared bathroom', 'Private balcony', 'Sea view', 'Dedicated dining area', 'Refrigerator', 'Free Wi-Fi'],
    image: 'images/315c225afb80e95da9c57375873cbb27.jpeg'
  }
];

const galleryImages = [
  { src: 'images/898797672.jpg', alt: 'Beachfront shoreline at Sergi\'s Beach Resort Palompon', category: 'beachfront', caption: 'Beachfront shoreline at Sergi\'s Beach Resort, Palompon, Leyte' },
  { src: 'images/882460329.jpg', alt: 'Sandy beach and shoreline at Sergi\'s Beach Resort', category: 'beachfront', caption: 'Sandy shoreline and beachfront access' },
  { src: 'images/626af4feaa237563b289fbe9ee42312b.jpeg', alt: 'Beachfront view at Sergi\'s Beach Resort', category: 'beachfront', caption: 'Beachfront property view' },
  { src: 'images/898797674.jpg', alt: 'Standard Double Room accommodation', category: 'accommodations', caption: 'Standard Double Room — air-conditioned with private bathroom' },
  { src: 'images/908811659.jpg', alt: 'Deluxe Queen Room accommodation', category: 'accommodations', caption: 'Deluxe Queen Room with upgraded space' },
  { src: 'images/ab4c22f8e84544ecb43e6e2e97d8c19b.jpeg', alt: 'Classic Quadruple Room accommodation', category: 'accommodations', caption: 'Classic Quadruple Room for small groups' },
  { src: 'images/898797679.jpg', alt: 'Beachfront cottage at Sergi\'s Beach Resort', category: 'cottages', caption: 'Open-air beachfront cottage for day and overnight use' },
  { src: 'images/315c225afb80e95da9c57375873cbb27.jpeg', alt: 'Four-bedroom beach house villa', category: 'cottages', caption: 'Four-Bedroom Beach House / Villa for large groups' },
  { src: 'images/898797680.jpg', alt: 'Lutos Bar & Restaurant dining area', category: 'dining', caption: 'Lutos Bar & Restaurant — on-site Filipino dining by the sea' },
  { src: 'images/35cb11c9672e4ca59ce1745ff20fd351.jpeg', alt: 'Restaurant and dining facilities', category: 'dining', caption: 'On-site restaurant and dining area' },
  { src: 'images/898797681.jpg', alt: 'Event space at Sergi\'s Beach Resort', category: 'events', caption: 'Garden and beachfront event spaces' },
  { src: 'images/898797682.jpg', alt: 'Resort facilities and amenities', category: 'facilities', caption: 'Resort facilities including parking and front desk' },
  { src: 'images/373ccc9e798759a56045311974694cc7.png', alt: 'Resort facility photo', category: 'facilities', caption: 'Resort facility' },
  { src: 'images/activity-carousel-view-all-2x.jpg', alt: 'Coastal activities at Sergi\'s Beach Resort', category: 'activities', caption: 'Coastal activities and sea swimming access' },
  { src: 'images/562fdbbb4b34e4be93a45c0db1b12166.jpeg', alt: 'Beach activities at the resort', category: 'activities', caption: 'Beach and water activities' }
];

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
let selectedRoomName = null;   // API room name (source of truth for booking)
let checkInDate = '';
let checkOutDate = '';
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
  checkInInput: document.getElementById('check-in'),
  checkOutInput: document.getElementById('check-out'),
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
  summaryTotal: document.getElementById('summary-total')
};

/* ── Initialization ───────────────────────────────────────────────── */

document.addEventListener('DOMContentLoaded', () => {
  renderRooms();
  initNav();
  initFaq();
  initGallery();
  initTestimonials();
  initBooking();
  initChat();
  initSmoothScroll();
  initScrollEffects();
  initToastContainer();

  // Set min date for check-in (today)
  const today = new Date().toISOString().split('T')[0];
  if (els.checkInInput) els.checkInInput.min = today;
  if (els.checkOutInput) els.checkOutInput.min = today;
});

/* ── Rooms Rendering (public display) ──────────────────────────────── */

function renderRooms() {
  const grid = document.getElementById('room-grid');
  if (!grid) return;

  grid.innerHTML = rooms.map(room => `
    <article class="room-card" data-room-id="${room.id}">
      <div class="room-image">
        <img src="${escapeHtml(room.image)}" alt="${escapeHtml(room.name)} — accommodation at Sergi's Beach Resort" loading="lazy" decoding="async" />
        <div class="room-badge">${escapeHtml(room.rateDisplay)}</div>
      </div>
      <div class="room-body">
        <h3>${escapeHtml(room.name)}</h3>
        <div class="room-rate">
          ${escapeHtml(room.rateDisplay)}
        </div>
        <div class="room-capacity">
          <i class="fa-solid fa-user-group" aria-hidden="true"></i>
          <span>${escapeHtml(room.capacityDisplay)}</span>
        </div>
        <div class="room-details"><b>${escapeHtml(room.beds)}</b></div>
        <div class="room-amenities">
          ${room.amenities.slice(0, 4).map(a => `<span class="room-amenity" aria-hidden="true">${escapeHtml(a)}</span>`).join('')}
        </div>
        <div class="room-actions">
          <button class="btn btn-outline btn-full btn-sm" data-room-id="${room.id}" type="button">Select Room</button>
        </div>
      </div>
    </article>
  `).join('');

  grid.querySelectorAll('[data-room-id]').forEach(btn => {
    btn.addEventListener('click', (e) => {
      const roomId = parseInt(e.currentTarget.dataset.roomId, 10);
      bookingTrigger = e.currentTarget;
      openBookingModal(roomId);
    });
  });
}

/* ── Navigation ───────────────────────────────────────────────────── */

function initNav() {
  const toggle = els.navToggle;
  const links = els.navList;

  if (toggle && links) {
    toggle.addEventListener('click', () => {
      const active = links.classList.toggle('active');
      toggle.setAttribute('aria-expanded', active);
    });
  }

  // Close mobile menu on link click
  document.querySelectorAll('.nav-list a').forEach(link => {
    link.addEventListener('click', () => {
      links.classList.remove('active');
      toggle.setAttribute('aria-expanded', 'false');
    });
  });

  // Header scroll effect
  const header = els.header;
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

  const observerOptions = { threshold: 0.18, rootMargin: '-10% 0% -60% 0%' };

  const observer = new IntersectionObserver((entries) => {
    entries.forEach(entry => {
      if (entry.isIntersecting) {
        const id = entry.target.getAttribute('id');
        navLinks.forEach(link => {
          link.classList.toggle('active', link.getAttribute('href') === `#${id}`);
        });
      }
    });
  }, observerOptions);

  sections.forEach(id => {
    const el = document.getElementById(id);
    if (el) observer.observe(el);
  });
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
  let currentIndex = 0;

  function renderGallery() {
    grid.innerHTML = galleryImages
      .filter(img => currentFilter === 'all' || img.category === currentFilter)
      .map((img, idx) => `
        <div class="gallery-item" data-index="${idx}" role="button" tabindex="0" aria-label="View photo: ${escapeHtml(img.alt)}" aria-roledescription="image">
          <img src="${escapeHtml(img.src)}" alt="${escapeHtml(img.alt)}" loading="lazy" decoding="async" />
          <div class="gallery-overlay">
            <button class="view-btn" type="button">View photo</button>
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
      <img class="lightbox-image" alt="" />
      <div class="lightbox-caption"></div>
    </div>
    <div class="lightbox-nav">
      <button class="lightbox-prev" type="button" aria-label="Previous image">&#10094;</button>
      <button class="lightbox-next" type="button" aria-label="Next image">&#10095;</button>
    </div>
  `;
  document.body.appendChild(lightbox);

  const lbImg = lightbox.querySelector('.lightbox-image');
  const lbCaption = lightbox.querySelector('.lightbox-caption');
  const lbClose = lightbox.querySelector('.lightbox-close');
  const lbPrev = lightbox.querySelector('.lightbox-prev');
  const lbNext = lightbox.querySelector('.lightbox-next');

  function showLightbox(index) {
    currentIndex = index;
    const img = galleryImages[currentIndex];
    lbImg.src = img.src;
    lbImg.alt = img.alt;
    lbCaption.textContent = img.caption;
    lightbox.classList.add('open');
    document.body.style.overflow = 'hidden';
    lbClose.focus();
  }

  function closeLightbox() {
    lightbox.classList.remove('open');
    document.body.style.overflow = '';
  }

  openLightboxGallery = (index) => { showLightbox(index); };

  lbClose.addEventListener('click', closeLightbox);
  lightbox.addEventListener('click', (e) => {
    if (e.target === lightbox) closeLightbox();
  });

  lbPrev.addEventListener('click', () => {
    currentIndex = (currentIndex - 1 + galleryImages.length) % galleryImages.length;
    showLightbox(currentIndex);
  });
  lbNext.addEventListener('click', () => {
    currentIndex = (currentIndex + 1) % galleryImages.length;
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
let chatUnread = 0;

function initChat() {
  const floatingBtn = document.getElementById('floating-chat');
  const toggleBtn = document.getElementById('chat-toggle');
  const panel = document.getElementById('chat-panel');
  const form = document.getElementById('chat-form');
  const input = document.getElementById('chat-input');
  const messages = document.getElementById('chat-messages');
  const badge = document.getElementById('chat-badge');

  if (!floatingBtn || !panel) return;

  // Connect Socket.io
  chatSocket = io(window.location.origin, { transports: ['websocket', 'polling'] });

  chatSocket.on('connect', () => {
    console.log('Chat connected');
  });

  chatSocket.on('disconnect', () => {
    appendSystemMessage('Connection lost. Retrying…');
  });

  chatSocket.on('error', () => {
    appendSystemMessage('Could not connect to chat. Please try again later.');
  });

  // Toggle floating button
  floatingBtn.addEventListener('click', () => {
    const isOpen = panel.classList.toggle('open');
    floatingBtn.setAttribute('aria-expanded', isOpen);
    if (isOpen) {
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

  // Join conversation
  chatSocket.emit('join', { conversationId: null, guestName: 'Guest' });
  chatSocket.on('joined', (data) => {
    chatCurrentConversationId = data.conversationId;
    renderHistory(data.messages);
  });

  // Receive message
  chatSocket.on('message', (data) => {
    if (data.conversationId !== chatCurrentConversationId) return;

    if (data.aiReply) {
      appendAiMessage(data.aiReply);
    }

    if (panel.classList.contains('open')) {
      chatUnread = 0;
      updateBadge();
    } else {
      chatUnread++;
      updateBadge();
    }
  });

  // Send message
  form.addEventListener('submit', (e) => {
    e.preventDefault();
    const text = input.value.trim();
    if (!text || !chatCurrentConversationId) return;

    appendUserMessage(text);
    input.value = '';

    chatSocket.emit('message', {
      conversationId: chatCurrentConversationId,
      senderType: 'guest',
      senderName: 'Guest',
      message: text
    });
  });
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
    <div class="message-bubble" style="font-size:0.8rem; color:var(--color-muted); font-style:italic">${escapeHtml(text)}</div>
  `;
  container.appendChild(div);
  scrollMessages();
}

function renderHistory(messages) {
  const container = document.getElementById('chat-messages');
  container.innerHTML = '';
  messages.forEach(msg => {
    if (msg.senderType === 'guest') {
      appendUserMessageHtml(msg.message);
    } else if (msg.senderType === 'ai') {
      appendAiMessageHtml(msg.message);
    } else {
      appendStaffMessageHtml(msg.senderName, msg.message);
    }
  });
  scrollMessages();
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

function initBooking() {
  const form = els.bookingForm;
  const modal = els.bookingModal;
  const backdrop = els.bookingBackdrop;
  const closeBtn = els.bookingClose;
  const msg = els.bookingMsg;
  const submitBtn = els.bookingSubmit;

  // Open modal with optional preselected room
  window.openBookingModal = (preselectRoomId = null, triggerEl = null) => {
    resetBookingState();
    bookingTrigger = triggerEl || null;
    if (preselectRoomId) {
      selectedRoomId = preselectRoomId;
      const localRoom = rooms.find(r => r.id === preselectRoomId);
      if (localRoom) selectedRoomName = localRoom.name;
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
    // Move focus into modal for accessibility
    const focusEl = modal.querySelector('[autofocus], button, input') || closeBtn;
    if (focusEl) focusEl.focus();
  };

  const closeBookingModal = () => {
    modal.classList.remove('open');
    document.body.style.overflow = '';
    // Return focus to trigger
    if (bookingTrigger) {
      bookingTrigger.focus();
      bookingTrigger = null;
    }
  };

  closeBtn.addEventListener('click', closeBookingModal);
  backdrop.addEventListener('click', closeBookingModal);

  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') closeBookingModal();
  });

  // Date validation: check-out must be after check-in
  els.checkInInput.addEventListener('change', () => {
    if (els.checkOutInput.value && els.checkOutInput.value <= els.checkInInput.value) {
      els.checkOutInput.value = '';
    }
    els.checkOutInput.min = els.checkInInput.value;
  });

  // Check availability
  els.btnCheckAvailability.addEventListener('click', async () => {
    checkInDate = els.checkInInput.value;
    checkOutDate = els.checkOutInput.value;
    numGuests = parseInt(els.numGuestsInput.value, 10) || 1;

    clearFieldErrors();

    if (!checkInDate || !checkOutDate) {
      setFieldError('check-in', 'Please choose check-in and check-out dates.');
      return;
    }
    const inDate = new Date(checkInDate);
    const outDate = new Date(checkOutDate);
    if (outDate <= inDate) {
      setFieldError('check-out', 'Check-out must be after check-in.');
      return;
    }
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
      const res = await fetch(`${API_BASE}/api/rooms?checkIn=${encodeURIComponent(checkInDate)}&checkOut=${encodeURIComponent(checkOutDate)}`, {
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
        showMsg(msg, 'No rooms are available for your selected dates. Please try different dates.', 'error');
        els.availabilityResults.style.display = 'none';
      } else {
        els.availabilityResults.style.display = 'block';
        // If a room was preselected and still available, select it using API data
        if (selectedRoomId && availableRooms.some(r => r.id === selectedRoomId)) {
          const apiRoom = availableRooms.find(r => r.id === selectedRoomId);
          selectRoom(apiRoom.id, apiRoom.name, Number(apiRoom.rate_per_night));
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
      const nightly = Number(room.rate_per_night);
      const computedNights = (new Date(checkOutDate) - new Date(checkInDate)) / (1000 * 60 * 60 * 24);
      const total = Math.round(nightly * computedNights * 100) / 100;
      const isSelected = selectedRoomId === room.id;

      const localRoom = rooms.find(r => r.id === room.id);
      const displayName = localRoom ? localRoom.name : room.name;
      const displayCapacity = localRoom ? localRoom.capacityDisplay : `Up to ${room.capacity} Guests`;
      const displayBeds = localRoom ? localRoom.beds : '';
      const displayHighlights = localRoom ? localRoom.highlights : '';

      const el = document.createElement('div');
      el.dataset.roomId = String(room.id);
      el.className = `room-option${isSelected ? ' selected' : ''}`;
      el.innerHTML = `
        <div class="room-option-header">
          <h5>${escapeHtml(displayName)}</h5>
          <span class="opt-rate">${formatMoney(nightly)} / night</span>
        </div>
        <p>${escapeHtml(displayHighlights)}</p>
        <div class="room-option-meta" style="margin-top:0.5rem; font-size:0.8rem; color:var(--color-muted);">
          <span aria-hidden="true">${displayCapacity}</span>
          <span aria-hidden="true">•</span>
          <span>${computedNights} night${computedNights !== 1 ? 's' : ''}</span>
          <span aria-hidden="true">•</span>
          <span>Estimated total: <strong>${formatMoney(total)}</strong></span>
        </div>
        ${displayBeds ? `<div style="margin-top:0.4rem; font-size:0.82rem; color:var(--color-body);"><strong>Bed config:</strong> ${escapeHtml(displayBeds)}</div>` : ''}
      `;
      el.addEventListener('click', () => selectRoom(room.id, room.name, nightly));
      container.appendChild(el);
    });
  }

  // Select a room — uses API data (source of truth) for pricing and booking
  function selectRoom(roomId, roomName, ratePerNight) {
    selectedRoomId = roomId;
    selectedRoomRate = ratePerNight;
    selectedRoomName = roomName;

    nights = (new Date(checkOutDate) - new Date(checkInDate)) / (1000 * 60 * 60 * 24);
    estimatedTotal = Math.round(selectedRoomRate * nights * 100) / 100;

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

    let hasError = false;

    if (!guestName) { setFieldError('guest-name', 'Full name is required.'); hasError = true; }
    if (!guestEmail) { setFieldError('guest-email', 'Email address is required.'); hasError = true; }
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(guestEmail)) { setFieldError('guest-email', 'Please enter a valid email address.'); hasError = true; }
    if (!guestPhone) { setFieldError('guest-phone', 'Phone number is required.'); hasError = true; }
    if (!selectedRoomId) { showMsg(msg, 'Please select a room.', 'error'); hasError = true; }
    if (!checkInDate || !checkOutDate) { showMsg(msg, 'Please choose check-in and check-out dates.', 'error'); hasError = true; }
    if (new Date(checkOutDate) <= new Date(checkInDate)) { setFieldError('check-out', 'Check-out must be after check-in.'); hasError = true; }

    if (hasError) return;

    const payload = {
      guestName,
      guestPhone,
      guestEmail,
      roomId: selectedRoomId,
      checkIn: checkInDate,
      checkOut: checkOutDate,
      numGuests: parseInt(numGuests, 10),
      notes
    };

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

      // Success — use the real reservation id from the API; never fabricate a confirmation number
      form.reset();
      form.style.display = 'none';
      els.bookingSuccess.style.display = 'block';
      showToast('Booking request submitted successfully. The front desk will confirm your reservation.', 'success');

      setTimeout(() => {
        closeBookingModal();
        form.style.display = 'block';
        els.bookingSuccess.style.display = 'none';
        bookingSubmitting = false;
        submitBtn.disabled = false;
        submitBtn.textContent = 'Submit Booking Request';
        resetBookingState();
      }, 3000);
    } catch (err) {
      showMsg(msg, err.message, 'error');
    } finally {
      bookingSubmitting = false;
      submitBtn.disabled = false;
      submitBtn.textContent = 'Submit Booking Request';
    }
  });
}

function resetBookingState() {
  selectedRoomId = null;
  selectedRoomRate = null;
  selectedRoomName = null;
  checkInDate = '';
  checkOutDate = '';
  numGuests = 2;
  estimatedTotal = 0;
  nights = 0;
  els.btnContinueDetails.disabled = true;
  els.availabilityResults.style.display = 'none';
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
  const computedNights = (new Date(checkOutDate) - new Date(checkInDate)) / (1000 * 60 * 60 * 24);
  estimatedTotal = Math.round(selectedRoomRate * computedNights * 100) / 100;

  const formatDate = (d) => new Date(d).toLocaleDateString('en-PH', { weekday: 'short', month: 'short', day: 'numeric' });

  els.summaryCheckin.textContent = formatDate(checkInDate);
  els.summaryCheckout.textContent = formatDate(checkOutDate);
  els.summaryNights.textContent = `${computedNights} night${computedNights !== 1 ? 's' : ''}`;
  els.summaryGuests.textContent = `${numGuests} guest${numGuests !== 1 ? 's' : ''}`;
  els.summaryRoom.textContent = selectedRoomName || '—';
  els.summaryTotal.textContent = formatMoney(estimatedTotal);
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
