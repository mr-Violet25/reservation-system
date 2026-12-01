/* ==========================================================================
   Sergi's Beach Resort — Portal Frontend JS
   ========================================================================== */

const API_BASE = ''; // same origin
const SOCKET_URL = window.location.origin;

let socket = null;
let currentConversationId = null;
let chatUnread = 0;

/* ------------------------------------------------------------------ */
/*  Data                                                              */
/* ------------------------------------------------------------------ */

const ROOM_IMAGE = 'images/hero-beach.svg';

const rooms = [
  {
    id: 1,
    name: 'Standard Double Room',
    rate: '₱1,600 / night',
    capacity: 'Up to 2 Guests',
    beds: '1 Double/Full Bed • Private Bathroom',
    highlights: 'Air-conditioned, flat-screen TV, refrigerator, free Wi-Fi. Ideal for couples or solo travelers heading to Kalanggaman Island.',
    icon: 'fa-solid fa-bed',
    image: ROOM_IMAGE
  },
  {
    id: 2,
    name: 'Deluxe Queen Room',
    rate: '₱1,800 / night',
    capacity: 'Up to 2 Guests',
    beds: '1 Queen Bed • Private Bathroom (~161 sq ft)',
    highlights: 'Upgraded space with queen bedding, air conditioning, refrigerator, flat-screen TV, and free Wi-Fi.',
    icon: 'fa-solid fa-bed',
    image: ROOM_IMAGE
  },
  {
    id: 3,
    name: 'Classic Quadruple Room',
    rate: '₱1,900 / night',
    capacity: 'Up to 4 Guests',
    beds: '2 Bunk Beds • Private Bathroom',
    highlights: 'Budget-friendly setup for small groups or barkadas, equipped with A/C, refrigerator, TV, and free Wi-Fi.',
    icon: 'fa-solid fa-bed',
    image: ROOM_IMAGE
  },
  {
    id: 4,
    name: 'Family Room',
    rate: '₱6,000 / night',
    capacity: 'Up to 8 Guests',
    beds: '2 Queen Beds + 4 Single/Twin Beds + 1 Futon • Private Bathroom (~538 sq ft)',
    highlights: 'Spacious family suite with air conditioning, refrigerator, TV, and easy access to the beach.',
    icon: 'fa-solid fa-bed',
    image: ROOM_IMAGE
  },
  {
    id: 5,
    name: 'Four-Bedroom Beach House / Villa',
    rate: '₱11,300 / night',
    capacity: 'Up to 14 Guests',
    beds: '4 Full Beds • Shared Bathroom (~1,615 sq ft)',
    highlights: 'Private balcony with sea view, dedicated dining area, refrigerator, A/C, and room for large reunions or company outings.',
    icon: 'fa-solid fa-house',
    image: ROOM_IMAGE
  }
];

/* ------------------------------------------------------------------ */
/*  Init                                                              */
/* ------------------------------------------------------------------ */

document.addEventListener('DOMContentLoaded', () => {
  renderRooms();
  initNav();
  initFaq();
  initChat();
  initBooking();
  initSmoothScroll();
});

/* ------------------------------------------------------------------ */
/*  Rooms                                                             */
/* ------------------------------------------------------------------ */

function renderRooms() {
  const grid = document.getElementById('room-grid');
  if (!grid) return;

  grid.innerHTML = rooms.map(room => `
    <article class="room-card">
      <div class="room-image">
        <img src="${escapeHtml(room.image)}" alt="${escapeHtml(room.name)}" loading="lazy" />
      </div>
      <div class="room-body">
        <h3>${escapeHtml(room.name)}</h3>
        <div class="room-rate">${escapeHtml(room.rate)}</div>
        <div class="room-capacity">${escapeHtml(room.capacity)}</div>
        <div class="room-details"><b>${escapeHtml(room.beds)}</b></div>
        <div class="room-highlights">${escapeHtml(room.highlights)}</div>
        <div class="room-actions">
          <button class="btn-room" data-room-id="${room.id}">Book This Room</button>
        </div>
      </div>
    </article>
  `).join('');

  grid.querySelectorAll('.btn-room').forEach(btn => {
    btn.addEventListener('click', (e) => {
      const roomId = parseInt(e.currentTarget.dataset.roomId, 10);
      openBookingModal(roomId);
    });
  });
}

/* ------------------------------------------------------------------ */
/*  Navigation                                                        */
/* ------------------------------------------------------------------ */

function initNav() {
  const toggle = document.querySelector('.nav-toggle');
  const links = document.querySelector('.nav-links');

  if (toggle && links) {
    toggle.addEventListener('click', () => {
      const active = links.classList.toggle('active');
      toggle.setAttribute('aria-expanded', active);
    });
  }

  // Close mobile menu when clicking a link
  document.querySelectorAll('.nav-links a').forEach(link => {
    link.addEventListener('click', () => {
      links.classList.remove('active');
      toggle.setAttribute('aria-expanded', 'false');
    });
  });

  // Navbar scroll effect
  const nav = document.getElementById('main-nav');
  window.addEventListener('scroll', () => {
    if (window.scrollY > 50) {
      nav.style.boxShadow = '0 2px 10px rgba(0,0,0,0.08)';
    } else {
      nav.style.boxShadow = 'none';
    }
  });
}

/* ------------------------------------------------------------------ */
/*  FAQ                                                               */
/* ------------------------------------------------------------------ */

function initFaq() {
  document.querySelectorAll('.faq-question').forEach(btn => {
    btn.addEventListener('click', () => {
      const item = btn.closest('.faq-item');
      const open = item.classList.toggle('open');
      btn.setAttribute('aria-expanded', open);
    });
  });
}

/* ------------------------------------------------------------------ */
/*  Smooth Scroll                                                     */
/* ------------------------------------------------------------------ */

function initSmoothScroll() {
  document.querySelectorAll('a[href^="#"]').forEach(link => {
    link.addEventListener('click', (e) => {
      const target = document.querySelector(link.getAttribute('href'));
      if (target) {
        e.preventDefault();
        target.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    });
  });
}

/* ------------------------------------------------------------------ */
/*  Booking Modal                                                     */
/* ------------------------------------------------------------------ */

function initBooking() {
  const modal = document.getElementById('booking-modal');
  const backdrop = document.getElementById('booking-backdrop');
  const closeBtn = document.getElementById('booking-close');
  const form = document.getElementById('booking-form');
  const msg = document.getElementById('booking-msg');
  const submitBtn = document.getElementById('booking-submit');
  const roomSelect = document.querySelector('select[name="roomId"]');

  // Populate room dropdown
  if (roomSelect) {
    rooms.forEach(room => {
      const opt = document.createElement('option');
      opt.value = room.id;
      opt.textContent = `${room.name} — ${room.rate}`;
      roomSelect.appendChild(opt);
    });

    // Set min dates (today + 1 day)
    const today = new Date().toISOString().split('T')[0];
    document.querySelector('input[name="checkIn"]').min = today;
    document.querySelector('input[name="checkOut"]').min = today;
  }

  const openBookingModal = (roomId) => {
    if (roomSelect) roomSelect.value = roomId;
    modal.style.display = 'block';
    document.body.style.overflow = 'hidden';
    msg.style.display = 'none';
    msg.className = 'form-msg';
    form.reset();
  };

  const closeBookingModal = () => {
    modal.style.display = 'none';
    document.body.style.overflow = '';
  };

  closeBtn.addEventListener('click', closeBookingModal);
  backdrop.addEventListener('click', closeBookingModal);

  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') closeBookingModal();
  });

  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    msg.style.display = 'none';

    const formData = new FormData(form);
    const payload = {
      guestName: formData.get('guestName'),
      guestPhone: formData.get('guestPhone'),
      guestEmail: formData.get('guestEmail'),
      roomId: parseInt(formData.get('roomId'), 10),
      checkIn: formData.get('checkIn'),
      checkOut: formData.get('checkOut'),
      numGuests: parseInt(formData.get('numGuests'), 10),
      notes: formData.get('notes') || null
    };

    // Basic validation
    if (!payload.checkIn || !payload.checkOut) {
      showMsg(msg, 'Please choose check-in and check-out dates.', 'error');
      return;
    }
    const inDate = new Date(payload.checkIn);
    const outDate = new Date(payload.checkOut);
    if (outDate <= inDate) {
      showMsg(msg, 'Check-out must be after check-in.', 'error');
      return;
    }

    submitBtn.disabled = true;
    submitBtn.textContent = 'Booking…';

    try {
      const res = await fetch(`${API_BASE}/api/reservations`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });

      const data = await res.json();

      if (!res.ok) {
        throw new Error(data.error || 'Booking failed. Please try again.');
      }

      showMsg(msg, `Reservation #${data.reservation.id} confirmed! Your booking is now at our front desk.`, 'success');
      form.reset();
      setTimeout(closeBookingModal, 2000);
    } catch (err) {
      showMsg(msg, err.message, 'error');
    } finally {
      submitBtn.disabled = false;
      submitBtn.textContent = 'Confirm Booking';
    }
  });
}

function showMsg(el, text, type) {
  el.textContent = text;
  el.className = `form-msg ${type}`;
  el.style.display = 'block';
}

/* ------------------------------------------------------------------ */
/*  Chat (Socket.io)                                                  */
/* ------------------------------------------------------------------ */

function initChat() {
  const toggle = document.getElementById('chat-toggle');
  const panel = document.getElementById('chat-panel');
  const closeBtn = document.getElementById('chat-close');
  const form = document.getElementById('chat-form');
  const input = document.getElementById('chat-input');
  const messages = document.getElementById('chat-messages');
  const badge = document.getElementById('chat-badge');

  if (!toggle || !panel) return;

  // Connect Socket.io
  socket = io(SOCKET_URL, { transports: ['websocket', 'polling'] });

  socket.on('connect', () => {
    console.log('Chat connected');
  });

  socket.on('disconnect', () => {
    appendSystemMessage('Connection lost. Retrying…');
  });

  socket.on('error', () => {
    appendSystemMessage('Could not connect to chat. Please try again later.');
  });

  // Toggle panel
  toggle.addEventListener('click', () => {
    const isOpen = panel.classList.toggle('open');
    toggle.setAttribute('aria-expanded', isOpen);
    if (isOpen) {
      chatUnread = 0;
      updateBadge();
      toggle.querySelector('i').className = 'fa-solid fa-xmark';
    } else {
      toggle.querySelector('i').className = 'fa-solid fa-comments';
    }
  });

  closeBtn.addEventListener('click', (e) => {
    e.stopPropagation();
    panel.classList.remove('open');
    toggle.querySelector('i').className = 'fa-solid fa-comments';
  });

  // Join conversation
  socket.emit('join', { conversationId: null, guestName: 'Guest' });
  socket.on('joined', (data) => {
    currentConversationId = data.conversationId;
    renderHistory(data.messages);
  });

  // Receive message
  socket.on('message', (data) => {
    if (data.conversationId !== currentConversationId) return;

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
    if (!text || !currentConversationId) return;

    appendUserMessage(text);
    input.value = '';

    socket.emit('message', {
      conversationId: currentConversationId,
      senderType: 'guest',
      senderName: 'Guest',
      message: text
    });
  });
}

function appendUserMessage(text) {
  const messages = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message staff';
  div.innerHTML = `
    <div class="message-bubble">${escapeHtml(text)}</div>
    <div class="message-time">You</div>
  `;
  messages.appendChild(div);
  scrollMessages();
}

function appendAiMessage(text) {
  const messages = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message ai';
  div.innerHTML = `
    <div class="message-avatar">AI</div>
    <div class="message-bubble">${escapeHtml(text)}</div>
    <div class="message-time">Just now</div>
  `;
  messages.appendChild(div);
  scrollMessages();
}

function appendSystemMessage(text) {
  const messages = document.getElementById('chat-messages');
  const div = document.createElement('div');
  div.className = 'message ai';
  div.innerHTML = `
    <div class="message-bubble" style="font-size:0.8rem; color:#93A1A6; font-style:italic">${escapeHtml(text)}</div>
  `;
  messages.appendChild(div);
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

/* ------------------------------------------------------------------ */
/*  Helpers                                                           */
/* ------------------------------------------------------------------ */

function escapeHtml(text) {
  if (!text) return '';
  const div = document.createElement('div');
  div.textContent = text;
  return div.innerHTML;
}
