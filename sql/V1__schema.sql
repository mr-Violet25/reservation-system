-- Sergi's Beach Resort and Hotel - database schema (single-file setup).
--
-- One file is all you need to create the database on a new machine:
--
--   mysql -u sergis_app -p < sql/V1__schema.sql
--
-- It creates the `sergis_resort` database, every table, the settings and the
-- sample rooms. Run it once, as the application account (V1 creates the
-- database itself, so do not select one first).
--
-- Optional demo data is at the very end of this file, commented out. Uncomment
-- and run that block only after the first Admin has been created through the
-- app's first-run setup; it is never needed on real data.

CREATE DATABASE IF NOT EXISTS sergis_resort
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE sergis_resort;

CREATE TABLE users (
  id INT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  full_name VARCHAR(100) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role ENUM('FRONT_DESK','MANAGER') NOT NULL DEFAULT 'FRONT_DESK',
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_login TIMESTAMP NULL
);

CREATE TABLE rooms (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(50) NOT NULL UNIQUE,
  type VARCHAR(40) NOT NULL,
  capacity INT NOT NULL CHECK (capacity > 0),
  rate_per_night DECIMAL(10,2) NOT NULL CHECK (rate_per_night >= 0),
  active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE guests (
  id INT AUTO_INCREMENT PRIMARY KEY,
  full_name VARCHAR(100) NOT NULL,
  phone VARCHAR(30),
  email VARCHAR(100),
  notes VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_guest_name (full_name),
  -- The portal matches repeat guests by email or phone on every online booking.
  INDEX idx_guest_email (email),
  INDEX idx_guest_phone (phone)
);

CREATE TABLE reservations (
  id INT AUTO_INCREMENT PRIMARY KEY,
  guest_id INT NOT NULL,
  room_id INT NOT NULL,
  check_in DATE NOT NULL,
  check_out DATE NOT NULL,
  check_in_time TIME NOT NULL DEFAULT '14:00:00',
  check_out_time TIME NOT NULL DEFAULT '12:00:00',
  num_guests INT NOT NULL CHECK (num_guests > 0),
  subtotal DECIMAL(10,2) NOT NULL,              -- rate_at_booking * nights
  discount_percent DECIMAL(5,2) NOT NULL DEFAULT 0 CHECK (discount_percent BETWEEN 0 AND 100),
  total DECIMAL(10,2) NOT NULL,                 -- subtotal after discount
  status ENUM('PENDING','CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
  notes VARCHAR(500),
  created_by INT NULL,                          -- NULL for online portal bookings
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  booking_source ENUM('FRONT_DESK','ONLINE') NOT NULL DEFAULT 'FRONT_DESK',
  CONSTRAINT fk_res_guest FOREIGN KEY (guest_id) REFERENCES guests(id),
  CONSTRAINT fk_res_room  FOREIGN KEY (room_id)  REFERENCES rooms(id),
  CONSTRAINT fk_res_user  FOREIGN KEY (created_by) REFERENCES users(id),
  CONSTRAINT chk_dates CHECK (check_out > check_in),
  INDEX idx_room_dates (room_id, check_in, check_out),
  INDEX idx_status_dates (status, check_in, check_out)
);

CREATE TABLE payments (
  id INT AUTO_INCREMENT PRIMARY KEY,
  reservation_id INT NOT NULL,
  amount DECIMAL(10,2) NOT NULL CHECK (amount <> 0),   -- negative = refund
  method ENUM('CASH','GCASH','MAYA','BANK_TRANSFER','CARD','OTHER') NOT NULL,
  reference VARCHAR(60),                               -- e.g. transaction/reference number
  note VARCHAR(200),
  paid_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  received_by INT NOT NULL,
  CONSTRAINT fk_pay_res  FOREIGN KEY (reservation_id) REFERENCES reservations(id),
  CONSTRAINT fk_pay_user FOREIGN KEY (received_by) REFERENCES users(id),
  INDEX idx_pay_res (reservation_id)
);

CREATE TABLE settings (
  setting_key VARCHAR(50) PRIMARY KEY,
  setting_value VARCHAR(200) NOT NULL
);
INSERT INTO settings VALUES
  ('front_desk_max_discount_percent','10'),
  ('check_in_time','14:00'),
  ('check_out_time','12:00'),
  -- Hours an unpaid ONLINE booking may hold its room before the portal cancels it.
  -- 0 keeps online bookings until the front desk acts on them.
  ('online_hold_hours','48');

CREATE TABLE audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  user_id INT NULL,                  -- NULL for failed logins and online portal actions
  username VARCHAR(50),
  action VARCHAR(40) NOT NULL,       -- e.g. RESERVATION_CREATED, PAYMENT_RECORDED, LOGIN_FAILED
  entity VARCHAR(30),                -- e.g. RESERVATION
  entity_id INT,
  details VARCHAR(500),
  INDEX idx_audit_at (at),
  INDEX idx_audit_entity (entity, entity_id)
);

INSERT INTO rooms (name, type, capacity, rate_per_night) VALUES
  ('Room 101','Standard Room',2,2500.00), ('Room 102','Standard Room',2,2500.00),
  ('Room 201','Family Room',5,4500.00),
  ('Cottage A','Beachfront Cottage',4,6000.00), ('Cottage B','Beachfront Cottage',4,6000.00),
  ('Villa Sergi','Villa',8,12000.00);

-- Chat conversations between a guest and resort staff (online portal)
CREATE TABLE conversations (
  id INT AUTO_INCREMENT PRIMARY KEY,
  guest_name VARCHAR(100) NOT NULL,
  guest_email VARCHAR(100),
  guest_phone VARCHAR(30),
  status ENUM('OPEN','WAITING_STAFF','RESOLVED','CLOSED') NOT NULL DEFAULT 'OPEN',
  needs_human BOOLEAN NOT NULL DEFAULT FALSE,
  reservation_id INT NULL,
  access_token CHAR(48) NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_conv_res FOREIGN KEY (reservation_id) REFERENCES reservations(id)
    ON DELETE SET NULL,
  INDEX idx_conversations_status (status),
  INDEX idx_conversations_updated (updated_at),
  INDEX idx_conversations_res (reservation_id)
);

-- Individual chat messages within a conversation
CREATE TABLE chat_messages (
  id INT AUTO_INCREMENT PRIMARY KEY,
  conversation_id INT NOT NULL,
  sender_type ENUM('guest','staff','ai') NOT NULL,
  sender_name VARCHAR(100) NOT NULL,
  message TEXT NOT NULL,
  client_message_id VARCHAR(64) NULL,
  ai_handled BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_chat_conv FOREIGN KEY (conversation_id) REFERENCES conversations(id)
    ON DELETE CASCADE,
  UNIQUE KEY uq_chat_client_message (conversation_id, client_message_id),
  INDEX idx_chat_conv (conversation_id, created_at)
);

-- Internal staff chat messages (Front Desk <-> Manager)
CREATE TABLE staff_chat_messages (
  id INT AUTO_INCREMENT PRIMARY KEY,
  sender_id INT NULL,
  sender_name VARCHAR(100) NOT NULL,
  sender_role VARCHAR(20) NOT NULL,
  message TEXT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_staff_chat_sender FOREIGN KEY (sender_id) REFERENCES users(id)
    ON DELETE SET NULL,
  INDEX idx_staff_chat_created (created_at)
);

-- Website content (CMS) shared by the desktop app and the online portal.
USE sergis_resort;

CREATE TABLE site_content (
  content_key   VARCHAR(60) PRIMARY KEY,
  content_value TEXT NOT NULL,
  updated_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

INSERT IGNORE INTO site_content (content_key, content_value) VALUES
  ('hero_title',
   'A quiet stretch of *Leyte coastline*, all yours.'),
  ('hero_lead',
   'Beachfront rooms, open cottages and a four-bedroom villa just minutes from the Kalanggaman Island jump-off. Simple comforts, warm Filipino hospitality, and the sea at your doorstep.'),
  ('about_title',
   'A natural beach, not a resort pool deck.'),
  ('about_lead',
   'Sergi''s is a beachfront property where the sea meets the shore. No crowds, no pool deck — just direct access to the water, quiet garden and picnic areas, and the unhurried rhythm of coastal Leyte.'),
  ('about_body',
   'Whether you are planning a romantic escape, a family reunion or a company outing, our rooms, beachfront cottages and four-bedroom villa are ready to welcome you. Dine at Lutos Bar & Restaurant, celebrate by the sea, or simply listen to the waves.'),
  ('contact_address',
   'Sitio Buaya, Barangay Sabang, Palompon, Leyte 6538, Philippines'),
  ('phone_primary',  '+63 905 618 3919'),
  ('phone_secondary','+63 948 232 8528'),
  ('email',          'sergisresortandhotel@gmail.com'),
  ('facebook_handle','@sergibeachresort'),
  ('facebook_url',   'https://www.facebook.com/sergibeachresort');

CREATE TABLE room_site_content (
  room_id     INT PRIMARY KEY,
  display_tag VARCHAR(40)  NULL,
  beds        VARCHAR(180) NULL,
  highlights  VARCHAR(500) NULL,
  amenities   VARCHAR(400) NULL,
  image_path  VARCHAR(255) NULL,
  sort_order  INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_room_site_room FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE
);

INSERT IGNORE INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, sort_order)
SELECT id, 'Standard',
       '1 Double/Full Bed • Private Bathroom',
       'Air-conditioned, flat-screen TV, refrigerator, free Wi-Fi. Ideal for couples or solo travelers heading to Kalanggaman Island.',
       'Air conditioning, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
       10
FROM rooms WHERE name = 'Standard Double Room';

INSERT IGNORE INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, sort_order)
SELECT id, 'Deluxe',
       '1 Queen Bed • Private Bathroom (~161 sq ft)',
       'Upgraded space with queen bedding, air conditioning, refrigerator, flat-screen TV, and free Wi-Fi.',
       'Air conditioning, Queen bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
       20
FROM rooms WHERE name = 'Deluxe Queen Room';

INSERT IGNORE INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, sort_order)
SELECT id, 'Quad',
       '2 Bunk Beds • Private Bathroom',
       'Budget-friendly setup for small groups or barkadas, equipped with A/C, refrigerator, TV, and free Wi-Fi.',
       'Air conditioning, 2 bunk beds, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
       30
FROM rooms WHERE name = 'Classic Quadruple Room';

INSERT IGNORE INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, sort_order)
SELECT id, 'Family',
       '2 Queen Beds + 4 Single/Twin Beds + 1 Futon • Private Bathroom (~538 sq ft)',
       'Spacious family suite with air conditioning, refrigerator, TV, and easy access to the beach.',
       'Air conditioning, 2 queen beds, 4 twin beds, 1 futon, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
       40
FROM rooms WHERE name = 'Family Room';

INSERT IGNORE INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, sort_order)
SELECT id, 'Villa',
       '4 Full Beds • Shared Bathroom (~1,615 sq ft)',
       'Private balcony with sea view, dedicated dining area, refrigerator, A/C, and room for large reunions or company outings.',
       'Air conditioning, 4 full beds, Shared bathroom, Private balcony, Sea view, Dedicated dining area, Refrigerator, Free Wi-Fi',
       50
FROM rooms WHERE name = 'Four-Bedroom Beach House / Villa';

CREATE TABLE site_gallery (
  id         INT AUTO_INCREMENT PRIMARY KEY,
  title      VARCHAR(80) NOT NULL,
  caption    VARCHAR(200) NULL,
  category   ENUM('beachfront','accommodations','cottages','dining','events','facilities','activities')
             NOT NULL DEFAULT 'beachfront',
  image_path VARCHAR(255) NULL,
  sort_order INT NOT NULL DEFAULT 0,
  active     BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO site_gallery (title, caption, category, sort_order) VALUES
  ('Shoreline',  'Beachfront shoreline at Sergi''s Beach Resort, Palompon, Leyte', 'beachfront', 10),
  ('Shoreline',  'Sandy shoreline and beachfront access', 'beachfront', 20),
  ('Property',   'Beachfront property view', 'beachfront', 30),
  ('Standard',   'Standard Double Room — air-conditioned with private bathroom', 'accommodations', 40),
  ('Deluxe',     'Deluxe Queen Room with upgraded space', 'accommodations', 50),
  ('Quad',       'Classic Quadruple Room for small groups', 'accommodations', 60),
  ('Cottage',    'Open-air beachfront cottage for day and overnight use', 'cottages', 70),
  ('Villa',      'Four-Bedroom Beach House / Villa for large groups', 'cottages', 80),
  ('Lutos Bar',  'Lutos Bar & Restaurant — on-site Filipino dining by the sea', 'dining', 90),
  ('Restaurant', 'On-site restaurant and dining area', 'dining', 100),
  ('Events',     'Garden and beachfront event spaces', 'events', 110),
  ('Facilities', 'Resort facilities including parking and front desk', 'facilities', 120),
  ('Facilities', 'Resort facility', 'facilities', 130),
  ('Activities', 'Coastal activities and sea swimming access', 'activities', 140),
  ('Activities', 'Beach and water activities', 'activities', 150);

-- Optional demo data (commented out). Uncomment and run only after the first
-- Admin exists. Never run on real data.
/*
USE sergis_resort;

SET @admin := (SELECT id FROM users WHERE role = 'MANAGER' AND active = 1 ORDER BY id LIMIT 1);
SELECT IF(@admin IS NULL,
          'No active Admin found. Start the app once and complete first-run setup.',
          'Seeding demo guests and reservations.') AS status;

INSERT INTO guests (full_name, phone, email, notes) VALUES
  ('Maria Santos',    '0917 555 1234', 'maria.santos@example.com', 'Regular guest, prefers a cottage'),
  ('Juan Dela Cruz',  '0918 222 3333', NULL, 'Arrived early, in house'),
  ('Ana Reyes',       '0919 888 7777', 'ana.reyes@example.com', NULL),
  ('Pedro Lim',       '0920 111 2222', NULL, 'Cancelled; deposit refunded');

SET @maria := (SELECT id FROM guests WHERE full_name = 'Maria Santos' ORDER BY id DESC LIMIT 1);
SET @juan  := (SELECT id FROM guests WHERE full_name = 'Juan Dela Cruz' ORDER BY id DESC LIMIT 1);
SET @ana   := (SELECT id FROM guests WHERE full_name = 'Ana Reyes' ORDER BY id DESC LIMIT 1);
SET @pedro := (SELECT id FROM guests WHERE full_name = 'Pedro Lim' ORDER BY id DESC LIMIT 1);

SET @cottage_a := (SELECT id FROM rooms WHERE name = 'Cottage A');
SET @cottage_b := (SELECT id FROM rooms WHERE name = 'Cottage B');
SET @family    := (SELECT id FROM rooms WHERE name = 'Room 201');
SET @standard  := (SELECT id FROM rooms WHERE name = 'Room 101');

INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@maria, @cottage_a, CURDATE(), CURDATE() + INTERVAL 3 DAY, 2,
        18000.00, 5.00, 17100.00, 'CONFIRMED', 'Beach view requested', @admin);
SET @r1 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r1, 5000.00, 'GCASH', 'DEMO-R1', 'Initial deposit', @admin);

INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@juan, @family, CURDATE() - INTERVAL 1 DAY, CURDATE() + INTERVAL 2 DAY, 4,
        13500.00, 0.00, 13500.00, 'CHECKED_IN', 'Extra towels', @admin);
SET @r2 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r2, 6750.00, 'CASH', NULL, 'Half payment at check-in', @admin);

INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@ana, @cottage_b, CURDATE() + INTERVAL 2 DAY, CURDATE() + INTERVAL 5 DAY, 4,
        18000.00, 10.00, 16200.00, 'CONFIRMED', NULL, @admin);
SET @r3 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r3, 8000.00, 'MAYA', 'DEMO-R3', 'Partial payment', @admin);

INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@pedro, @standard, CURDATE() + INTERVAL 6 DAY, CURDATE() + INTERVAL 8 DAY, 2,
        5000.00, 0.00, 5000.00, 'CANCELLED', 'Cancelled by phone', @admin);
SET @r4 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r4, 2500.00, 'GCASH', 'DEMO-R4', 'Deposit', @admin),
       (@r4, -2500.00, 'GCASH', 'DEMO-R4-REFUND', 'Refund after cancellation', @admin);

SELECT 'Demo data loaded.' AS status,
       (SELECT COUNT(*) FROM guests) AS guests,
       (SELECT COUNT(*) FROM reservations) AS reservations,
       (SELECT COUNT(*) FROM payments) AS payments;
*/
