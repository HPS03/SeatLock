undefined
## Seat inventory

- `POST /api/admin/events/{eventId}/seats` requires an admin session and CSRF header. Send `{"label":"A1","pricePaise":12000}` for a ₹120 seat. Labels are trimmed and case-sensitive. Duplicate labels within an event and attempts to add seats after the start return 409.
- `GET /api/events/{eventId}/seats` returns a public list ordered by label. Each entry includes `id`, `label`, `pricePaise` and `available`. An unknown event returns 404. A known event without seats returns an empty list.

Availability reflects active bookings and the event start time at the time of the query. Reading the list does not reserve a seat.

## Optional Redis cache

Set `EVENT_CACHE_ENABLED=true` to cache successful `GET /api/events/{id}` responses for five minutes. The default is off. Spring Boot connects to localhost on port 6379 by default. Set `SPRING_DATA_REDIS_URL` in the server environment to use another Redis instance. Use a separate Redis database per environment.

On a cache miss, SeatLock loads the event and venue from PostgreSQL and stores the JSON response under `seatlock:event:v1:{id}`. Redis connection failures fall back to PostgreSQL. Direct edits to event or venue data can take up to five minutes to appear. The event list and seat availability always query PostgreSQL.

Run `mvn -Dtest=EventCacheTest test` to check the cache logic with mocked Redis operations.

## Seat write lock

`SeatLock.withLock(seatId, work)` acquires a ten-second Redis lease for a single seat. All application instances must share the same Redis database. The event cache switch does not control locking. Contention returns HTTP 409. If Redis cannot confirm acquisition, the callback is skipped and the API returns 503.

Run a short database transaction inside the callback, including its commit. Keep payment calls and user interaction outside the lease. Release checks the request token atomically so a delayed request cannot delete a newer lock. The lease can expire while work is running. PostgreSQL's unique active-booking index remains the final safeguard.

This component is ready for the reservation service. No reservation endpoint is exposed yet. Run `mvn -Dtest=SeatLockTest test` for the mocked Redis tests.
