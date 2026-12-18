# SeatLock

SeatLock is a seat-booking system that handles competing requests for the same seats. Its main workflow covers event discovery, temporary seat holds, checkout and booking confirmation.

## Project origin

The original [SeatLock project](https://github.com/ShikharKothari0/SeatLock) is maintained by [Shikhar Kothari](https://github.com/ShikharKothari0).

The reference archive for this repository identifies [revision `875a0f2`](https://github.com/ShikharKothari0/SeatLock/tree/875a0f2ff97d78a28f9203eba5421bca47f6decc). See the [upstream commit history](https://github.com/ShikharKothari0/SeatLock/commits/master/) for the original development history and contributor credits.

## Run the backend

Use Java 21 and Maven. Create a PostgreSQL database named `seatlock` owned by a login role named `seatlock`, or override `DB_URL` and `DB_USER` to use an existing database.

Set `DB_PASSWORD` in your shell or IDE before running `mvn spring-boot:run`. The default JDBC URL is `jdbc:postgresql://localhost:5432/seatlock`. The HTTP port defaults to 8080 and can be changed with `PORT`. Hibernate validates the schema without creating or changing tables.

Run `mvn test` for the startup check. It uses an in-memory H2 database in PostgreSQL compatibility mode and requires no PostgreSQL credentials.

## Initialize PostgreSQL

Before the first startup, run `psql -U seatlock -h localhost -d seatlock -v ON_ERROR_STOP=1 -f db/001_initial.sql` from the project root against an empty database. Adjust the connection flags for your environment.

Seat labels are unique within an event. Prices and booked amounts use integer paise. Each booking records one seat and preserves the amount paid. A PostgreSQL partial unique index prevents duplicate active bookings while retaining cancellation history. The H2 startup check does not exercise that index.

## Customer sign-in

Use a same-origin client and keep the session cookie between requests. Use HTTPS outside local development.

1. Call `GET /api/auth/csrf`. Send the returned `token` using the returned `headerName` on each POST.
2. To register, POST JSON to `/api/auth/register` with `email` and `password` (12–128 characters). Expect 201 on success or 409 for a duplicate email.
3. POST `email` and `password` as URL-encoded form fields to `/api/auth/login`. Expect 204 on success or 401 for invalid credentials.
4. Fetch a fresh CSRF token after login. Call `GET /api/auth/me` to read the signed-in email.
5. POST to `/api/auth/logout` with the refreshed token to invalidate the session. Fetch a new token before signing in again.

Run `mvn -Dtest=AuthFlowTest test` to exercise this flow against H2.
