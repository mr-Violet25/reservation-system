require('dotenv').config();
const express = require('express');
const cors = require('cors');
const http = require('http');
const { Server } = require('socket.io');

const pool = require('./db');
const reservationRoutes = require('./routes/reservations');
const roomRoutes = require('./routes/rooms');
const guestRoutes = require('./routes/guests');
const siteRoutes = require('./routes/site');
const chatSocket = require('./socket/chat');

const fs = require('fs');
const path = require('path');
const app = express();
app.use(cors());
app.use(express.json());
app.use(express.static(path.join(__dirname, '..', 'public')));

// Photos uploaded from the desktop app's Website tab land here.
fs.mkdirSync(path.join(__dirname, '..', 'public', 'uploads'), { recursive: true });

app.use('/api/reservations', reservationRoutes);
app.use('/api/rooms', roomRoutes);
app.use('/api/guests', guestRoutes);
app.use('/api/site', siteRoutes);

app.get('/api/health', (_req, res) => {
  res.json({ ok: true });
});

const server = http.createServer(app);
const io = new Server(server, {
  cors: {
    origin: '*',
    methods: ['GET', 'POST']
  }
});

chatSocket(io, pool);

const PORT = Number(process.env.PORT) || 3000;
server.listen(PORT, () => {
  console.log(`Sergi's reservation portal API + Socket.io listening on :${PORT}`);
});
