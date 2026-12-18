ALTER TABLE bookings ADD COLUMN fee_paise bigint NOT NULL DEFAULT 0
    CHECK (fee_paise BETWEEN 0 AND amount_paise);
