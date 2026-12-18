CREATE TABLE booking_inbox (
    booking_id bigint PRIMARY KEY CHECK (booking_id > 0),
    seat_id bigint NOT NULL CHECK (seat_id > 0),
    amount_paise bigint NOT NULL CHECK (amount_paise >= 0),
    booked_at timestamp with time zone NOT NULL,
    received_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);
