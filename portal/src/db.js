const mysql = require('mysql2/promise');
require('dotenv').config();

/**
 * Shared MySQL connection pool. The portal and the desktop Swing app both
 * read/write the same sergis_resort database — there is no sync layer, no
 * Firebase, no cloud service. Everything runs on localhost.
 */
const pool = mysql.createPool({
  host: process.env.DB_HOST || '127.0.0.1',
  port: Number(process.env.DB_PORT) || 3306,
  user: process.env.DB_USER || 'sergis_app',
  password: process.env.DB_PASSWORD || '',
  database: process.env.DB_NAME || 'sergis_resort',
  waitForConnections: true,
  connectionLimit: 10,
  queueLimit: 0
});

pool.getConnection()
  .then((conn) => {
    console.log('Portal database pool connected to', process.env.DB_NAME || 'sergis_resort');
    conn.release();
  })
  .catch((err) => {
    console.error('Portal database pool failed to connect:', err.message);
  });

module.exports = pool;
