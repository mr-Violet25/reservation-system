-- V5: publish the resort's own photos and room copy on the public site.
--
-- V1 created room_site_content and site_gallery, but the room inserts were matched by
-- names that the live room list no longer uses, so only Cottage A had a row (and that row
-- pointed at an unrelated upload). The gallery tiles were all empty. The portal therefore
-- showed hatched placeholders on every room card and gallery tile.
--
-- This file is additive and idempotent:
--   * room copy is inserted when missing and only fills blank fields;
--   * the known wrong Cottage A photo is replaced, while any photo an editor uploaded is
--     left alone;
--   * gallery tiles are updated only while their image_path is still NULL.
--
-- It only needs SELECT/INSERT/UPDATE on sergis_resort, so it can be run as sergis_app.
-- Photographs live in portal/public/images/ and are committed with the portal.

USE sergis_resort;

INSERT INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, image_path, sort_order)
SELECT r.id, v.display_tag, v.beds, v.highlights, v.amenities, v.image_path, v.sort_order
FROM rooms r
JOIN (
  SELECT 'Room 101' AS room_name, 'Standard' AS display_tag,
         '1 Double/Full Bed • Private Bathroom' AS beds,
         'Air-conditioned room with a flat-screen TV, refrigerator and free Wi-Fi. A calm base for couples or solo travellers heading to Kalanggaman Island.' AS highlights,
         'Air conditioning, Double bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom' AS amenities,
         'images/898797679.jpg' AS image_path, 10 AS sort_order
  UNION ALL
  SELECT 'Room 102', 'Standard',
         '1 Double/Full Bed • Private Bathroom',
         'Air-conditioned room with a flat-screen TV, refrigerator and free Wi-Fi, close to the garden and the beach path.',
         'Air conditioning, Double bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
         'images/898797682.jpg', 20
  UNION ALL
  SELECT 'Room 201', 'Family',
         'Queen Bed + Bunk Beds • Private Bathroom',
         'A spacious family room with air conditioning, a refrigerator, TV and free Wi-Fi, with room for five guests and easy access to the beach.',
         'Air conditioning, Queen bed, Bunk beds, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
         'images/898797674.jpg', 30
  UNION ALL
  SELECT 'Cottage A', 'Cottage',
         'Open Cottage • Beachfront',
         'A beachfront cottage with a shaded veranda, steps from the sand. Ideal for day use or an overnight stay by the water.',
         'Beachfront, Shaded veranda, Seating area, Steps to the sand, Free Wi-Fi',
         'images/908811659.jpg', 40
  UNION ALL
  SELECT 'Cottage B', 'Cottage',
         'Open Cottage • Beachfront',
         'A second beachfront cottage with a shaded veranda and direct access to the shoreline.',
         'Beachfront, Shaded veranda, Seating area, Steps to the sand, Free Wi-Fi',
         'images/resort-cottages.jpg', 50
  UNION ALL
  SELECT 'Villa Sergi', 'Villa',
         'Four Bedrooms • Dining & Living Areas • Sea View',
         'A private four-bedroom beach house with a sea-view balcony, dedicated dining and living space — made for families, reunions and company outings.',
         'Air conditioning, Four bedrooms, Private balcony, Sea view, Dining area, Living area, Refrigerator, Free Wi-Fi',
         'images/898797672.jpg', 60
) AS v ON v.room_name = r.name
ON DUPLICATE KEY UPDATE
  room_site_content.display_tag = COALESCE(room_site_content.display_tag, VALUES(display_tag)),
  room_site_content.beds = COALESCE(room_site_content.beds, VALUES(beds)),
  room_site_content.highlights = COALESCE(room_site_content.highlights, VALUES(highlights)),
  room_site_content.amenities = COALESCE(room_site_content.amenities, VALUES(amenities)),
  room_site_content.image_path = CASE
    WHEN room_site_content.image_path IS NULL
      OR room_site_content.image_path = 'uploads/room-4-1796255022444.jpg'
    THEN VALUES(image_path)
    ELSE room_site_content.image_path
  END,
  room_site_content.sort_order = IF(room_site_content.sort_order = 0,
                                    VALUES(sort_order),
                                    room_site_content.sort_order);

-- Beachfront and property views.
UPDATE site_gallery
   SET title = 'Shoreline',
       caption = 'The resort shoreline at golden hour, Palompon, Leyte',
       image_path = 'images/resort-shoreline.jpg'
 WHERE sort_order = 10 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Beachfront',
       caption = 'The beachfront terrace and cottages, steps from the sand',
       image_path = 'images/resort-cottages.jpg'
 WHERE sort_order = 20 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Property',
       caption = 'The property entrance and gardens on the Palompon coast',
       image_path = 'images/882460329.jpg'
 WHERE sort_order = 30 AND image_path IS NULL
 LIMIT 1;

-- Rooms.
UPDATE site_gallery
   SET title = 'Standard',
       caption = 'Standard Double Room with air conditioning and a private bathroom',
       image_path = 'images/898797679.jpg'
 WHERE sort_order = 40 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Deluxe',
       caption = 'Deluxe room with upgraded bedding and space to unwind',
       image_path = 'images/898797682.jpg'
 WHERE sort_order = 50 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Quad',
       caption = 'Private bathroom in the Quad room',
       image_path = 'images/898797681.jpg'
 WHERE sort_order = 60 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Cottage',
       caption = 'Beachfront cottages for day use and overnight stays',
       image_path = 'images/908811659.jpg'
 WHERE sort_order = 70 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Villa',
       caption = 'Living area in the four-bedroom Villa Sergi',
       image_path = 'images/898797674.jpg'
 WHERE sort_order = 80 AND image_path IS NULL
 LIMIT 1;

-- Dining, events, facilities and activities.
UPDATE site_gallery
   SET title = 'Lutos Bar',
       caption = 'Lutos Bar & Restaurant — on-site Filipino dining by the sea',
       image_path = 'images/898797672.jpg'
 WHERE sort_order = 90 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET active = FALSE
 WHERE sort_order = 100 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Events',
       caption = 'Garden and beachfront spaces for celebrations',
       image_path = 'images/resort-cottages.jpg'
 WHERE sort_order = 110 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Facilities',
       caption = 'Private bathrooms with hot and cold showers',
       image_path = 'images/898797680.jpg'
 WHERE sort_order = 120 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET active = FALSE
 WHERE sort_order = 130 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET title = 'Activities',
       caption = 'Swimming, beachcombing and sunsets on the resort shoreline',
       image_path = 'images/resort-shoreline.jpg'
 WHERE sort_order = 140 AND image_path IS NULL
 LIMIT 1;

UPDATE site_gallery
   SET active = FALSE
 WHERE sort_order = 150 AND image_path IS NULL
 LIMIT 1;
