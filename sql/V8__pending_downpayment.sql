-- V8: pending online bookings awaiting downpayment confirmation
-- Online bookings now start as PENDING and are confirmed by the front desk
-- once a 50% downpayment is verified. PENDING reservations still block rooms.

ALTER TABLE reservations
  MODIFY COLUMN status ENUM('PENDING','CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED')
  NOT NULL DEFAULT 'CONFIRMED';

-- Proof of the online downpayment (transaction reference screenshot / receipt),
-- stored as a base64 data URL so the front desk can view it before confirming.
ALTER TABLE deposit_claims
  ADD COLUMN proof MEDIUMTEXT NULL AFTER reference;