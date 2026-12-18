undefined
## Seat inventory

- `POST /api/admin/events/{eventId}/seats` requires an admin session and CSRF header. Send `{"label":"A1","pricePaise":12000}` for a ₹120 seat. Labels are trimmed and case-sensitive. Duplicate labels within an event and attempts to add seats after the start return 409.
- `GET /api/events/{eventId}/seats` returns a public list ordered by label. Each entry includes `id`, `label`, `pricePaise` and `available`. An unknown event returns 404. A known event without seats returns an empty list.

Availability reflects active bookings and the event start time at the time of the query. Reading the list does not reserve a seat.
