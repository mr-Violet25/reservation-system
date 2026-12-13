require('dotenv').config();
const express = require('express');
const cors = require('cors');
const http = require('http');
const fs = require('fs');
const path = require('path');
const { Server } = require('socket.io');

const pool = require('./db');
const reservationRoutes = require('./routes/reservations');
const roomRoutes = require('./routes/rooms');
const siteRoutes = require('./routes/site');
const calendarRoutes = require('./routes/calendar');
const chatSocket = require('./socket/chat');
const chatRoutes = require('./routes/chat');
const { startOnlineHoldSweeper } = require('./lib/onlineHold');
const { createMailer, startNotificationWorker } = require('./lib/notifications');
const { securityHeaders, originAllowed } = require('./lib/securityHeaders');

const app = express();
app.disable('x-powered-by');
// Behind nginx or Cloudflare every request otherwise looks like it comes from the
// proxy, so one guest could exhaust the per-IP booking limit for everyone.
const trustProxy = process.env.TRUST_PROXY;
if (trustProxy) {
  app.set('trust proxy', trustProxy === 'true' ? 1 : trustProxy);
}
app.use(securityHeaders());
// Same-origin only unless ALLOWED_ORIGINS names another site explicitly.
app.use(cors({
  origin: (origin, callback) => callback(null, originAllowed(origin)),
  credentials: false
}));
// Booking forms are small, but a deposit proof is a base64 photo: allow up to 2 MB
// while still keeping a huge body from tying up the server.
app.use(express.json({ limit: '2mb' }));
app.use(express.static(path.join(__dirname, '..', 'public')));
// Serve project-level photo assets (e.g. photos/hero.png) used by the public site.
app.use('/photos', express.static(path.join(__dirname, '..', '..', 'photos')));

// Photos uploaded from the desktop app's Website tab land here.
fs.mkdirSync(path.join(__dirname, '..', 'public', 'uploads'), { recursive: true });

app.use('/api/reservations', reservationRoutes);
app.use('/api/rooms', roomRoutes);
app.use('/api/site', siteRoutes);
app.use('/api', calendarRoutes);
app.use('/api/chat', chatRoutes);

app.get('/api/health', async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ ok: true, database: true });
  } catch (err) {
    console.error('Health check failed:', err.message);
    res.status(503).json({ ok: false, database: false });
  }
});

// Unknown API routes answer as JSON instead of Express's HTML page.
app.use('/api', (_req, res) => {
  res.status(404).json({ error: 'Not found.' });
});

/**
 * One error handler for every route. Details go to the server log; the browser
 * only gets a generic message so SQL text, stack traces and driver diagnostics
 * never reach the guest.
 */
app.use((err, _req, res, _next) => {
  console.error('Request failed:', err);
  if (res.headersSent) {
    return next(err);
  }
  if (err.type === 'entity.too.large') {
    return res.status(413).json({ error: 'That request is too large.' });
  }
  if (err.type === 'entity.parse.failed') {
    return res.status(400).json({ error: 'That request could not be read.' });
  }
  const status = err.status && err.status >= 400 && err.status < 500 ? err.status : 500;
  res.status(status).json({
    error: status === 500
      ? 'Something went wrong on our side. Please try again.'
      : 'That request could not be completed.'
  });
});

const server = http.createServer(app);
const io = new Server(server, {
  cors: {
    origin: (origin, callback) => callback(null, originAllowed(origin)),
    methods: ['GET', 'POST']
  },
  // A guest message is at most 1 KB, so a small frame cap is plenty.
  maxHttpBufferSize: 64 * 1024
});

chatSocket(io, pool);
startOnlineHoldSweeper(pool);

// Guest notices are queued in MySQL first, so this worker only has to deliver.
startNotificationWorker(pool, createMailer());

const PORT = Number(process.env.PORT) || 3000;
server.listen(PORT, () => {
  console.log(`Sergi's reservation portal API + Socket.io listening on :${PORT}`);
  pool.getConnection()
    .then((conn) => {
      console.log('Portal database pool connected to', process.env.DB_NAME || 'sergis_resort');
      conn.release();
    })
    .catch((err) => {
      console.error('Portal database pool failed to connect:', err.message);
    });
});

module.exports = { app, server };
