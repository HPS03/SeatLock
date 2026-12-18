CREATE TABLE booking_outbox (
    booking_id bigint PRIMARY KEY REFERENCES bookings(id),
    seat_id bigint NOT NULL,
    amount_paise bigint NOT NULL CHECK (amount_paise >= 0),
    booked_at timestamp with time zone NOT NULL
);
