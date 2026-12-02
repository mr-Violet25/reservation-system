-- V3__cms.sql -- Website content (CMS) shared by the desktop app and the online portal.
-- Applied after V2__schema.sql, exactly once.
--
-- The desktop app writes these tables; the portal reads them through /api/site and
-- /api/rooms. Uploaded photos are files under portal/public/uploads and are referenced
-- here by their relative path (for example 'uploads/room-1-1700000000000.jpg').

USE sergis_resort;

-- Free-form page copy, edited from the desktop app's Website tab -----------------
CREATE TABLE IF NOT EXISTS site_content (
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

-- Marketing details per room, edited alongside the room in the desktop app -------
CREATE TABLE IF NOT EXISTS room_site_content (
  room_id     INT PRIMARY KEY,
  display_tag VARCHAR(40)  NULL,
  beds        VARCHAR(180) NULL,
  highlights  VARCHAR(500) NULL,
  amenities   VARCHAR(400) NULL,
  image_path  VARCHAR(255) NULL,
  sort_order  INT NOT NULL DEFAULT 0,
  CONSTRAINT fk_room_site_room FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE CASCADE
);

-- Seed the display copy the old site carried for these five room names. Any other
-- room starts empty and is filled in from the Website/Rooms screen.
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

-- Photo gallery tiles ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS site_gallery (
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
