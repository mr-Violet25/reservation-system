-- Demo seed: clears transactional data but keeps rooms, pictures (site content/gallery)
-- and staff accounts, then seeds realistic "system in use" data.
-- Run as MySQL administrator/root against sergis_resort:
--   mysql -u root -p sergis_resort < sql/seed_demo.sql
--
-- Safe to re-run: it deletes the seeded transactional rows first.

USE sergis_resort;
SET FOREIGN_KEY_CHECKS = 0;

-- Clear transactional / demo data. Rooms, users, settings, site content and gallery
-- (pictures) are intentionally left untouched.
DELETE FROM chat_events;
DELETE FROM chat_feedback;
DELETE FROM chat_messages;
DELETE FROM conversations;
DELETE FROM staff_chat_messages;
DELETE FROM deposit_claims;
DELETE FROM payments;
DELETE FROM notifications;
DELETE FROM audit_log;
DELETE FROM room_blocks;
DELETE FROM rate_rules;
DELETE FROM room_housekeeping;
DELETE FROM guests;
DELETE FROM reservations;

SET FOREIGN_KEY_CHECKS = 1;

-- Add more rooms so there are plenty for guests. Existing names are kept.
INSERT IGNORE INTO rooms (name, type, capacity, rate_per_night, active) VALUES
  ('Room 103','Standard Room',2,2600.00,TRUE),
  ('Room 104','Standard Room',2,2600.00,TRUE),
  ('Room 202','Family Room',5,4700.00,TRUE),
  ('Room 203','Family Room',6,5000.00,TRUE),
  ('Room 301','Deluxe Room',3,3500.00,TRUE),
  ('Room 302','Deluxe Room',3,3500.00,TRUE),
  ('Cottage C','Beachfront Cottage',4,6200.00,TRUE),
  ('Cottage D','Beachfront Cottage',6,7500.00,TRUE),
  ('Villa Maria','Villa',10,15000.00,TRUE),
  ('Dormitory 1','Dormitory',12,8000.00,TRUE);

-- Housekeeping rows for every room (clean by default).
INSERT IGNORE INTO room_housekeeping (room_id, status)
SELECT id, 'CLEAN' FROM rooms;

-- Mark a few rooms as not sellable to show a live housekeeping state.
UPDATE room_housekeeping SET status='DIRTY'
  WHERE room_id = (SELECT id FROM rooms WHERE name='Room 101');
UPDATE room_housekeeping SET status='INSPECTED'
  WHERE room_id = (SELECT id FROM rooms WHERE name='Room 201');
UPDATE room_housekeeping SET status='CLEAN'
  WHERE room_id = (SELECT id FROM rooms WHERE name='Cottage B');

SET @admin := (SELECT id FROM users WHERE role='MANAGER' AND active=1 ORDER BY id LIMIT 1);
SET @fd    := (SELECT id FROM users WHERE role='FRONT_DESK' AND active=1 ORDER BY id LIMIT 1);

-- Guests
INSERT INTO guests (full_name, phone, email, notes, consent_at, consent_version) VALUES
  ('Maria Santos','0917 555 1234','maria.santos@example.com','Regular guest, prefers a cottage', NOW(), '1.0'),
  ('Juan Dela Cruz','0918 222 3333',NULL,'Arrived early, in house', NOW(), '1.0'),
  ('Ana Reyes','0919 888 7777','ana.reyes@example.com',NULL, NOW(), '1.0'),
  ('Pedro Lim','0920 111 2222',NULL,'Cancelled; deposit refunded', NOW(), '1.0'),
  ('Liza Mendoza','0921 333 4444','liza.mendoza@example.com','Online booking, awaiting downpayment', NOW(), '1.0'),
  ('Carlo Bautista','0922 555 6666','carlo.bautista@example.com',NULL, NOW(), '1.0'),
  ('Jose Ramirez','0923 777 8888',NULL,'Checked out, paid in full', NOW(), '1.0'),
  ('Nina Garcia','0924 999 0000','nina.garcia@example.com','Family reunion', NOW(), '1.0'),
  ('Mark Torres','0925 111 2222',NULL,NULL, NOW(), '1.0'),
  ('Sofia Cruz','0926 333 4444','sofia.cruz@example.com','Villa booking', NOW(), '1.0');

SET @maria := (SELECT id FROM guests WHERE full_name='Maria Santos' ORDER BY id DESC LIMIT 1);
SET @juan  := (SELECT id FROM guests WHERE full_name='Juan Dela Cruz' ORDER BY id DESC LIMIT 1);
SET @ana   := (SELECT id FROM guests WHERE full_name='Ana Reyes' ORDER BY id DESC LIMIT 1);
SET @pedro := (SELECT id FROM guests WHERE full_name='Pedro Lim' ORDER BY id DESC LIMIT 1);
SET @liza  := (SELECT id FROM guests WHERE full_name='Liza Mendoza' ORDER BY id DESC LIMIT 1);
SET @carlo := (SELECT id FROM guests WHERE full_name='Carlo Bautista' ORDER BY id DESC LIMIT 1);
SET @jose  := (SELECT id FROM guests WHERE full_name='Jose Ramirez' ORDER BY id DESC LIMIT 1);
SET @nina  := (SELECT id FROM guests WHERE full_name='Nina Garcia' ORDER BY id DESC LIMIT 1);
SET @mark  := (SELECT id FROM guests WHERE full_name='Mark Torres' ORDER BY id DESC LIMIT 1);
SET @sofia := (SELECT id FROM guests WHERE full_name='Sofia Cruz' ORDER BY id DESC LIMIT 1);

SET @cottage_a := (SELECT id FROM rooms WHERE name='Cottage A');
SET @cottage_b := (SELECT id FROM rooms WHERE name='Cottage B');
SET @family    := (SELECT id FROM rooms WHERE name='Room 201');
SET @standard  := (SELECT id FROM rooms WHERE name='Room 101');
SET @room103   := (SELECT id FROM rooms WHERE name='Room 103');
SET @room202   := (SELECT id FROM rooms WHERE name='Room 202');
SET @room301   := (SELECT id FROM rooms WHERE name='Room 301');
SET @cottage_c := (SELECT id FROM rooms WHERE name='Cottage C');
SET @villa_m   := (SELECT id FROM rooms WHERE name='Villa Maria');
SET @dorm      := (SELECT id FROM rooms WHERE name='Dormitory 1');

-- Reservations
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@maria, @cottage_a, CURDATE(), CURDATE() + INTERVAL 3 DAY, '14:00:00','12:00:00', 2,
  18000.00, 5.00, 17100.00, 'CONFIRMED', 'Beach view requested', @admin, 'FRONT_DESK', 0,0);
SET @r1 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r1, 5000.00, 'GCASH', 'DEMO-R1', 'Initial deposit', @admin);

INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@juan, @family, CURDATE() - INTERVAL 1 DAY, CURDATE() + INTERVAL 2 DAY, '14:00:00','12:00:00', 4,
  13500.00, 0.00, 13500.00, 'CHECKED_IN', 'Extra towels', @admin, 'FRONT_DESK', 0,0);
SET @r2 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r2, 6750.00, 'CASH', NULL, 'Half payment at check-in', @admin);

INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@ana, @cottage_b, CURDATE() + INTERVAL 2 DAY, CURDATE() + INTERVAL 5 DAY, '14:00:00','12:00:00', 4,
  18000.00, 10.00, 16200.00, 'CONFIRMED', NULL, @admin, 'FRONT_DESK', 0,0);
SET @r3 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r3, 8000.00, 'MAYA', 'DEMO-R3', 'Partial payment', @admin);

INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@pedro, @standard, CURDATE() + INTERVAL 6 DAY, CURDATE() + INTERVAL 8 DAY, '14:00:00','12:00:00', 2,
  5000.00, 0.00, 5000.00, 'CANCELLED', 'Cancelled by phone', @admin, 'FRONT_DESK', 0,0);
SET @r4 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by) VALUES
  (@r4, 2500.00, 'GCASH', 'DEMO-R4', 'Deposit', @admin),
  (@r4, -2500.00, 'GCASH', 'DEMO-R4-REFUND', 'Refund after cancellation', @admin);

-- Pending online booking awaiting downpayment
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@liza, @room103, CURDATE() + INTERVAL 4 DAY, CURDATE() + INTERVAL 6 DAY, '14:00:00','12:00:00', 2,
  5200.00, 0.00, 5200.00, 'PENDING', 'Online booking', NULL, 'ONLINE', 0,0);
SET @r5 := LAST_INSERT_ID();
INSERT INTO deposit_claims (reservation_id, amount, method, reference, status)
VALUES (@r5, 2600.00, 'GCASH', 'GCASH-REF-123', 'PENDING');

-- Checked out, fully paid
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@jose, @room301, CURDATE() - INTERVAL 5 DAY, CURDATE() - INTERVAL 2 DAY, '14:00:00','12:00:00', 2,
  10500.00, 0.00, 10500.00, 'CHECKED_OUT', NULL, @fd, 'FRONT_DESK', 0,0);
SET @r6 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r6, 10500.00, 'CASH', NULL, 'Full payment', @fd);

-- Future confirmed with discount
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@carlo, @room202, CURDATE() + INTERVAL 7 DAY, CURDATE() + INTERVAL 10 DAY, '14:00:00','12:00:00', 3,
  14100.00, 8.00, 12972.00, 'CONFIRMED', 'Weekend promo', @admin, 'FRONT_DESK', 0,0);
SET @r7 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r7, 6000.00, 'BANK_TRANSFER', 'BT-7788', 'Deposit', @admin);

-- Family reunion, confirmed
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@nina, @cottage_c, CURDATE() + INTERVAL 10 DAY, CURDATE() + INTERVAL 13 DAY, '14:00:00','12:00:00', 4,
  18600.00, 5.00, 17670.00, 'CONFIRMED', 'Family reunion', @fd, 'FRONT_DESK', 0,0);
SET @r8 := LAST_INSERT_ID();

-- Villa booking, confirmed with deposit claim accepted
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@sofia, @villa_m, CURDATE() + INTERVAL 14 DAY, CURDATE() + INTERVAL 17 DAY, '14:00:00','12:00:00', 8,
  45000.00, 0.00, 45000.00, 'CONFIRMED', 'Villa booking', NULL, 'ONLINE', 0,0);
SET @r9 := LAST_INSERT_ID();
INSERT INTO deposit_claims (reservation_id, amount, method, reference, status, reviewed_by, reviewed_at)
VALUES (@r9, 22500.00, 'GCASH', 'GCASH-VILLA-9', 'ACCEPTED', @admin, NOW());
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r9, 22500.00, 'GCASH', 'GCASH-VILLA-9', 'Accepted deposit claim', @admin);

-- Dormitory group, pending
INSERT INTO reservations (guest_id, room_id, check_in, check_out, check_in_time, check_out_time, num_guests,
  subtotal, discount_percent, total, status, notes, created_by, booking_source, service_charge, tax_amount)
VALUES (@mark, @dorm, CURDATE() + INTERVAL 3 DAY, CURDATE() + INTERVAL 5 DAY, '14:00:00','12:00:00', 10,
  16000.00, 0.00, 16000.00, 'PENDING', 'School group', @fd, 'FRONT_DESK', 0,0);
SET @r10 := LAST_INSERT_ID();

-- Website listing (pictures) for the new rooms, reusing existing resort photos.
INSERT IGNORE INTO room_site_content
  (room_id, display_tag, beds, highlights, amenities, image_path, sort_order)
SELECT r.id, v.display_tag, v.beds, v.highlights, v.amenities, v.image_path, v.sort_order
FROM rooms r
JOIN (
  SELECT 'Room 103' AS room_name, 'Standard' AS display_tag,
         '1 Double/Full Bed • Private Bathroom' AS beds,
         'Air-conditioned standard room, close to the garden path.' AS highlights,
         'Air conditioning, Double bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom' AS amenities,
         'images/898797679.jpg' AS image_path, 11 AS sort_order
  UNION ALL
  SELECT 'Room 104', 'Standard',
         '1 Double/Full Bed • Private Bathroom',
         'Air-conditioned standard room with a quiet garden view.',
         'Air conditioning, Double bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
         'images/898797682.jpg', 12
  UNION ALL
  SELECT 'Room 202', 'Family',
         'Queen Bed + Bunk Beds • Private Bathroom',
         'Spacious family room for up to five guests.',
         'Air conditioning, Queen bed, Bunk beds, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
         'images/898797674.jpg', 31
  UNION ALL
  SELECT 'Room 203', 'Family',
         'Two Queen Beds • Private Bathroom',
         'Large family room for up to six guests.',
         'Air conditioning, Two queen beds, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom',
         'images/898797674.jpg', 32
  UNION ALL
  SELECT 'Room 301', 'Deluxe',
         '1 Queen Bed • Private Bathroom',
         'Deluxe room with upgraded bedding and a private balcony.',
         'Air conditioning, Queen bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom, Balcony',
         'images/898797681.jpg', 51
  UNION ALL
  SELECT 'Room 302', 'Deluxe',
         '1 Queen Bed • Private Bathroom',
         'Deluxe room with a garden view.',
         'Air conditioning, Queen bed, Flat-screen TV, Refrigerator, Free Wi-Fi, Private bathroom, Balcony',
         'images/898797681.jpg', 52
  UNION ALL
  SELECT 'Cottage C', 'Cottage',
         'Open Cottage • Beachfront',
         'Third beachfront cottage with a shaded veranda.',
         'Beachfront, Shaded veranda, Seating area, Steps to the sand, Free Wi-Fi',
         'images/908811659.jpg', 41
  UNION ALL
  SELECT 'Cottage D', 'Cottage',
         'Open Cottage • Beachfront',
         'Larger beachfront cottage for groups.',
         'Beachfront, Shaded veranda, Seating area, Steps to the sand, Free Wi-Fi',
         'images/908811659.jpg', 42
  UNION ALL
  SELECT 'Villa Maria', 'Villa',
         'Five Bedrooms • Dining & Living Areas • Sea View',
         'Private villa for large families and reunions.',
         'Air conditioning, Five bedrooms, Private balcony, Sea view, Dining area, Living area, Refrigerator, Free Wi-Fi',
         'images/898797672.jpg', 61
  UNION ALL
  SELECT 'Dormitory 1', 'Dormitory',
         'Bunk Beds • Shared Bathroom',
         'Budget dormitory for groups and school trips.',
         'Air conditioning, Bunk beds, Shared bathroom, Free Wi-Fi',
         'images/898797680.jpg', 70
) AS v ON v.room_name = r.name
ON DUPLICATE KEY UPDATE room_id = room_id;

-- Backfill booking references for any without one.
UPDATE reservations
   SET booking_reference = CONCAT('SBR-', LPAD(id, 6, '0'))
 WHERE booking_reference IS NULL;

-- Room block (maintenance)
INSERT INTO room_blocks (room_id, start_date, end_date, reason, created_by)
VALUES (@standard, CURDATE() + INTERVAL 1 DAY, CURDATE() + INTERVAL 3 DAY, 'Repainting', @admin);

-- Seasonal rate rule
INSERT INTO rate_rules (name, room_id, start_date, end_date, adjustment_percent, active)
VALUES ('Holy Week peak', NULL, CURDATE() + INTERVAL 20 DAY, CURDATE() + INTERVAL 27 DAY, 25.00, TRUE);

-- Notifications
INSERT INTO notifications (channel, recipient, subject, body, related_type, related_id, status) VALUES
  ('EMAIL','maria.santos@example.com','Booking confirmed','Your reservation SBR is confirmed.','RESERVATION',@r1,'QUEUED'),
  ('EMAIL','liza.mendoza@example.com','Booking received','Your online booking is pending verification.','RESERVATION',@r5,'QUEUED');

-- Conversations + chat messages
INSERT INTO conversations (guest_name, guest_email, guest_phone, status, needs_human, reservation_id, access_token, priority, last_intent)
VALUES ('Liza Mendoza','liza.mendoza@example.com','0921 333 4444','WAITING_STAFF',TRUE,@r5,REPEAT('a',48),1,'booking');
SET @c1 := LAST_INSERT_ID();
INSERT INTO chat_messages (conversation_id, sender_type, sender_name, message, ai_handled) VALUES
  (@c1,'guest','Liza Mendoza','Hi, I booked online. When do I pay the downpayment?',FALSE),
  (@c1,'ai','Assistant','You can pay 50% via GCash and share the reference here.',TRUE),
  (@c1,'guest','Liza Mendoza','I sent GCash ref GCASH-REF-123 for 2600.',FALSE);

INSERT INTO conversations (guest_name, guest_email, guest_phone, status, needs_human, access_token, priority, last_intent)
VALUES ('Carlo Bautista','carlo.bautista@example.com','0922 555 6666','RESOLVED',FALSE,REPEAT('b',48),0,'rates');
SET @c2 := LAST_INSERT_ID();
INSERT INTO chat_messages (conversation_id, sender_type, sender_name, message, ai_handled) VALUES
  (@c2,'guest','Carlo Bautista','What are your rates for family rooms?',FALSE),
  (@c2,'ai','Assistant','Family rooms start at 4500 per night.',TRUE);

-- Staff chat
INSERT INTO staff_chat_messages (sender_id, sender_name, sender_role, message) VALUES
  (@fd,'Emjey Front Desk','FRONT_DESK','Cottage A guest requested extra towels.'),
  (@admin,'Emjey The Manager','MANAGER','Approved. Charge to housekeeping supplies.');

-- Audit log
INSERT INTO audit_log (user_id, username, action, entity, entity_id, details) VALUES
  (@admin,'emjey','RESERVATION_CREATED','RESERVATION',@r1,'Seeded demo reservation'),
  (@fd,'front_emjey','PAYMENT_RECORDED','RESERVATION',@r2,'Seeded payment'),
  (NULL,'ONLINE','RESERVATION_CREATED','RESERVATION',@r5,'Online booking seeded');

SELECT 'Demo data seeded.' AS status,
  (SELECT COUNT(*) FROM guests) AS guests,
  (SELECT COUNT(*) FROM reservations) AS reservations,
  (SELECT COUNT(*) FROM payments) AS payments,
  (SELECT COUNT(*) FROM conversations) AS conversations;
