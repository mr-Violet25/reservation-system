-- V6: per-user acceptance of the terms of use.
-- Run once as a MySQL administrator (the application account has no DDL rights):
--   mysql -u root -p < sql/V6__terms_acceptance.sql
--
-- Every staff account gets a row when it accepts the current terms version. Bumping
-- AppInfo.TERMS_VERSION makes the console ask everyone again. Safe to re-run.

USE sergis_resort;

CREATE TABLE IF NOT EXISTS user_terms_acceptance (
  user_id INT NOT NULL,
  terms_version VARCHAR(20) NOT NULL,
  accepted_at DATETIME NOT NULL,
  PRIMARY KEY (user_id, terms_version),
  CONSTRAINT fk_terms_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
