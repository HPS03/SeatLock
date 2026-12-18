undefined
## Seat inventory

- `POST /api/admin/events/{eventId}/seats` requires an admin session and CSRF header. Send `{"label":"A1","pricePaise":12000}` for a ₹120 seat. Labels are trimmed and case-sensitive. Duplicate labels within an event and attempts to add seats after the start return 409.
- `GET /api/events/{eventId}/seats` returns a public list ordered by label. Each entry includes `id`, `label`, `pricePaise` and `available`. An unknown event returns 404. A known event without seats returns an empty list.

Availability reflects active holds, active bookings and the event start time at the time of the query. Reading the list does not reserve a seat.

## Optional Redis cache

Set `EVENT_CACHE_ENABLED=true` to cache successful `GET /api/events/{id}` responses for five minutes. The default is off. Spring Boot connects to localhost on port 6379 by default. Set `SPRING_DATA_REDIS_URL` in the server environment to use another Redis instance. Use a separate Redis database per environment.

On a cache miss, SeatLock loads the event and venue from PostgreSQL and stores the JSON response under `seatlock:event:v1:{id}`. Redis connection failures fall back to PostgreSQL. Direct edits to event or venue data can take up to five minutes to appear. The event list and seat availability always query PostgreSQL.

Run `mvn -Dtest=EventCacheTest test` to check the cache logic with mocked Redis operations.

## Seat write lock

`SeatLock.withLock(seatId, work)` acquires a ten-second Redis lease for a single seat. All application instances must share the same Redis database. The event cache switch does not control locking. Contention returns HTTP 409. If Redis cannot confirm acquisition, the callback is skipped and the API returns 503.

Run a short database transaction inside the callback, including its commit. Keep payment calls and user interaction outside the lease. Release checks the request token atomically so a delayed request cannot delete a newer lock. The lease can expire while work is running. PostgreSQL's unique active-booking index remains the final safeguard.

Run `mvn -Dtest=SeatLockTest test` for the mocked Redis tests.

## Temporary seat holds

Apply `db/003_seat_holds.sql` once after migrations 001 and 002, before starting this version. Redis must be running for hold requests even when the event cache is disabled.

Send `POST /api/holds` with the signed-in session, fresh CSRF header and JSON body `{"seatId":7}`. A successful response (200) contains `seatId` and the UTC deadline `expiresAt`. The hold lasts five minutes or until the event starts, whichever comes first. Retrying as the same customer during a hold returns the existing deadline.

Redis serializes attempts. PostgreSQL locks the seat row and stores the owner and deadline. Expired holds immediately stop affecting availability and the next successful request overwrites the old fields. A missing seat returns 404. A booked seat, another customer's active hold or an event that has started returns 409. A hold does not confirm a booking.

## Booking confirmation and history

After a successful hold, send `POST /api/bookings/confirm` with the same signed-in session, CSRF header and JSON body `{"seatId":7,"expectedTotalPaise":13000}` using the total from your quote. The server calculates the final amount from the seat and configured fee. This step records a booking without processing a payment.

A successful request returns 200 with the receipt. Retrying after confirmation returns the same active booking for its owner. Missing, expired or other customers' holds return 409 when there is no active booking for the caller. Confirmation uses the same Redis lock as holds. The database transaction consumes the hold and inserts the booking together.

Call `GET /api/bookings?page=0&size=20` to see the signed-in customer's bookings, newest first, including cancelled entries. The maximum page size is 100.

## Booking prices

Apply `db/004_booking_fee.sql` once after migration 003. Existing bookings retain their totals with a zero fee. Set `BOOKING_FEE_PAISE` to a nonnegative flat fee per paid seat. The default is zero and free seats remain free.

While signed in, call `GET /api/bookings/quote?seatId=7` before confirmation. For example, a ₹125 seat with a ₹5 fee returns `{"basePaise":12500,"feePaise":500,"totalPaise":13000}`. A quote does not reserve a seat.

Send `totalPaise` as `expectedTotalPaise` when confirming. A mismatch or an omitted total for a nonzero fee returns 409. Refresh the quote and review it before retrying. The original seat-only request remains valid with zero fees. Receipts and history include the saved `price` breakdown and retain `amountPaise` as the total.
