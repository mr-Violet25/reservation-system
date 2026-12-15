-- V11: installment labels on payments and event packages on reservations
ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS installment_type VARCHAR(30) NULL;

ALTER TABLE reservations
    ADD COLUMN IF NOT EXISTS packages VARCHAR(500) NULL;