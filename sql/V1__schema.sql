-- Schema for the Sergi's Beach Resort and Hotel reservation system.
-- Run once, in order, against a MySQL 8 server. See sql/README.

CREATE DATABASE IF NOT EXISTS sergis_resort CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE sergis_resort;

CREATE TABLE users (
  id INT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  full_name VARCHAR(100) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role ENUM('FRONT_DESK','MANAGER','ADMIN') NOT NULL DEFAULT 'FRONT_DESK',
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
  INDEX idx_guest_name (full_name)
);

CREATE TABLE reservations (
  id INT AUTO_INCREMENT PRIMARY KEY,
  guest_id INT NOT NULL,
  room_id INT NOT NULL,
  check_in DATE NOT NULL,
  check_out DATE NOT NULL,
  num_guests INT NOT NULL CHECK (num_guests > 0),
  subtotal DECIMAL(10,2) NOT NULL,              -- rate_at_booking * nights
  discount_percent DECIMAL(5,2) NOT NULL DEFAULT 0 CHECK (discount_percent BETWEEN 0 AND 100),
  total DECIMAL(10,2) NOT NULL,                 -- subtotal after discount
  status ENUM('CONFIRMED','CHECKED_IN','CHECKED_OUT','CANCELLED') NOT NULL DEFAULT 'CONFIRMED',
  notes VARCHAR(500),
  created_by INT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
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
  ('check_out_time','12:00');

CREATE TABLE audit_log (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  user_id INT NULL,                  -- NULL only for failed logins by unknown usernames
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
