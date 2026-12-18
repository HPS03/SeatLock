ALTER TABLE seats
    ADD COLUMN hold_owner_id bigint REFERENCES app_users(id),
    ADD COLUMN hold_until timestamptz,
    ADD CONSTRAINT seat_hold_pair CHECK ((hold_owner_id IS NULL) = (hold_until IS NULL));
