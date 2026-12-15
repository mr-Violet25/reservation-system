-- V14: track installment terms and next due date on payments
USE sergis_resort;

ALTER TABLE payments
  ADD COLUMN IF NOT EXISTS installment_months INT NULL,
  ADD COLUMN IF NOT EXISTS next_due_date DATE NULL;