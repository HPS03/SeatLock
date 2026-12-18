ALTER TABLE bookings ADD COLUMN payment_status varchar(24) NOT NULL DEFAULT 'UNPAID'
    CHECK (payment_status IN ('UNPAID', 'NOT_REQUIRED', 'DEMO_DECLINED', 'DEMO_APPROVED'));
UPDATE bookings SET payment_status = 'NOT_REQUIRED' WHERE amount_paise = 0;
