-- Demo data for showing the system to the client. Never run this on real data.
--
-- Prerequisites:
--   1. sql/V1__schema.sql has been applied.
--   2. The application has been started once and an Admin was created, so the
--      seed rows have a real created_by/received_by user.
--
-- Usage:
--   mysql -u sergis_app -p sergis_resort < sql/seed-demo.sql
--
-- Dates are relative to CURDATE(), so the Today and Calendar screens have content
-- whenever the script is run. Rooms come from V1__schema.sql and are matched by name.

USE sergis_resort;

SET @admin := (SELECT id FROM users WHERE role = 'ADMIN' AND active = 1 ORDER BY id LIMIT 1);
SELECT IF(@admin IS NULL,
          'No active Admin found. Start the app once and complete first-run setup.',
          'Seeding demo guests and reservations.') AS status;

-- Guests ---------------------------------------------------------------------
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

-- 1. Arriving today, 3 nights, 5% discount (6000 x 3 = 18000 -> 17100).
INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@maria, @cottage_a, CURDATE(), CURDATE() + INTERVAL 3 DAY, 2,
        18000.00, 5.00, 17100.00, 'CONFIRMED', 'Beach view requested', @admin);
SET @r1 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r1, 5000.00, 'GCASH', 'DEMO-R1', 'Initial deposit', @admin);

-- 2. In house since yesterday, leaves in two days (4500 x 3 = 13500).
INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@juan, @family, CURDATE() - INTERVAL 1 DAY, CURDATE() + INTERVAL 2 DAY, 4,
        13500.00, 0.00, 13500.00, 'CHECKED_IN', 'Extra towels', @admin);
SET @r2 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r2, 6750.00, 'CASH', NULL, 'Half payment at check-in', @admin);

-- 3. Future booking, 3 nights, 10% discount (6000 x 3 = 18000 -> 16200).
INSERT INTO reservations (guest_id, room_id, check_in, check_out, num_guests,
                          subtotal, discount_percent, total, status, notes, created_by)
VALUES (@ana, @cottage_b, CURDATE() + INTERVAL 2 DAY, CURDATE() + INTERVAL 5 DAY, 4,
        18000.00, 10.00, 16200.00, 'CONFIRMED', NULL, @admin);
SET @r3 := LAST_INSERT_ID();
INSERT INTO payments (reservation_id, amount, method, reference, note, received_by)
VALUES (@r3, 8000.00, 'MAYA', 'DEMO-R3', 'Partial payment', @admin);

-- 4. Cancelled booking with a deposit refund (2500 paid, 2500 refunded).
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
