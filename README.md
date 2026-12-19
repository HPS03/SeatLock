# SeatLock

SeatLock is a seat-booking system that handles competing requests for the same seats. Its main workflow covers event discovery, temporary seat holds, checkout and booking confirmation.

**[Run locally](#run-locally-with-docker-compose) · [Make a first booking](#make-a-first-booking) · [Prepare a deployment](docs/deployment.md) · [Project origin](#project-origin)**

## How booking works

The React client uses a Spring Boot API with session authentication. Two customers can see the same available seat. When they both request it, Redis serializes the attempts and PostgreSQL records the winning hold. The other customer receives HTTP 409 and can choose another seat. The winner has up to five minutes to confirm. A unique database index prevents two active bookings for one seat.

| Component | Role |
| --- | --- |
| React, TypeScript and Vite | Event catalogue, seat selection, checkout, history and admin dashboard |
| Java 21 and Spring Boot | Authentication, permissions, pricing and booking transactions |
| PostgreSQL 16 | Persistent accounts, inventory, holds, bookings and event records |
| Redis 7.4 | Seat locks and optional event cache |
| Nginx | Single browser origin for the web app and API in Compose |

Payment simulation is optional. No real money changes hands. The local stack runs without Kafka.

## Run locally with Docker Compose

Use Docker Desktop with Linux containers or Docker Engine with Compose v2 supporting `--wait`. From the repository root, create a local configuration in PowerShell.

```powershell
if (!(Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

Set `DB_PASSWORD` to a long random alphanumeric value before the first start. Keep it private and reuse it with the same database volume. Set `WEB_PORT` if port 8080 is busy. Save the file and run the following command.

```powershell
docker compose up --build --wait
```

Open [SeatLock](http://127.0.0.1:8080) on the configured port. Nginx serves React and forwards `/api/` to Spring Boot. Only the web port is published on localhost. Check [readiness](http://127.0.0.1:8080/ready) or run `docker compose logs api db redis web` to diagnose startup problems.

PostgreSQL applies scripts 001 through 007 in order on a fresh volume. Existing volumes need any missing migrations applied manually. The catalogue starts empty. Register an account and follow the admin instructions below to create events. Run `docker compose exec db psql -U seatlock -d seatlock` to open the database console. Redis caching is enabled. Kafka and demo payments are disabled by default.

Run `docker compose down` to stop the stack and retain the database. Changing the password in the file alone does not change the password stored in an existing volume.

### Make a first booking

1. Register a local account under **Sign in**. To create the first admin, open the database console with `docker compose exec db psql -U seatlock -d seatlock`.
2. Replace the example email below with your registered email. Verify the account before granting access. The update should return exactly one row.

   ```sql
   SELECT id, email FROM app_users WHERE email = 'admin@example.org';
   UPDATE app_users SET is_admin = true
   WHERE email = 'admin@example.org' RETURNING id, email;
   ```

3. Exit with `\q`, sign out and sign back in. Under **Admin**, create a venue, a future event and a seat. Use a zero price with the default zero fee for a free booking.
4. In a private browser window, register and sign in as a customer. Select the event, hold the seat, review the total and confirm. Check **My bookings** for a single receipt.

### Test a booking in isolation

Run `python scripts/smoke.py` with Python 3.10+ and Docker Compose. The script uses a separate project, a random local port, a fresh database and simulated payments. It checks the frontend, account permissions, competing seat holds, fees, repeat confirmation, payment outcomes and booking history. It removes its own containers and volumes on exit.

## Run the backend

Use Java 21 and Maven. Create a PostgreSQL database named `seatlock` owned by a login role named `seatlock`, or override `DB_URL` and `DB_USER` to use an existing database.

Set `DB_PASSWORD` in your shell or IDE before running `mvn spring-boot:run`. The default JDBC URL is `jdbc:postgresql://localhost:5432/seatlock`. The HTTP port defaults to 8080 and can be changed with `PORT`. Hibernate validates the schema without creating or changing tables.

Run `mvn test` for the backend suite, including the startup check. It uses an in-memory H2 database in PostgreSQL compatibility mode and requires no PostgreSQL credentials.

## Initialize PostgreSQL

Before the first startup, run `psql -U seatlock -h localhost -d seatlock -v ON_ERROR_STOP=1 -f db/001_initial.sql` from the project root against an empty database. Repeat with each remaining SQL file in numerical order through 007 before starting the application. Adjust the connection flags for your environment.

Seat labels are unique within an event. Prices and booked amounts use integer paise. Each booking records one seat and preserves the amount paid. A PostgreSQL partial unique index prevents duplicate active bookings while retaining cancellation history. The H2 startup check does not exercise that index.

## Customer sign-in

Use a same-origin client and keep the session cookie between requests. Use HTTPS outside local development.

1. Call `GET /api/auth/csrf`. Send the returned `token` using the returned `headerName` on each POST.
2. To register, POST JSON to `/api/auth/register` with `email` and `password` (12–128 characters). Expect 201 on success or 409 for a duplicate email.
3. POST `email` and `password` as URL-encoded form fields to `/api/auth/login`. Expect 204 on success or 401 for invalid credentials.
4. Fetch a fresh CSRF token after login. Call `GET /api/auth/me` to read the signed-in email.
5. POST to `/api/auth/logout` with the refreshed token to invalidate the session. Fetch a new token before signing in again.

Run `mvn -Dtest=AuthFlowTest test` to exercise this flow against H2.

## Event catalogue

Apply `db/002_event_admin.sql` once after `db/001_initial.sql` and before starting this version. For a local database, run `psql -h localhost -U seatlock -d seatlock -v ON_ERROR_STOP=1 -1 -f db/002_event_admin.sql`.

All accounts start as customers. A database operator can grant event creation rights by setting `app_users.is_admin` to true for a verified account ID. Sign in again after a role change. Existing sessions retain their previous permissions until invalidated.

- `GET /api/events?page=0&size=20` lists upcoming events in start-time order, then ID order. Page numbers start at zero and size ranges from 1 to 100.
- `GET /api/events/{id}` returns event and venue details, including for past events.
- `POST /api/admin/events` requires an admin session and the CSRF header. Send JSON with an existing venue ID, a title and a future timestamp, for example `{"venueId":1,"title":"Music night","startsAt":"2030-05-10T13:30:00Z"}`. Success returns 201 and the event URL in the Location header.

On an empty database, sign in as an administrator and choose **Admin → New venue**.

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

## Optional demo payments

Apply `db/005_demo_payment.sql` after migration 004 before starting this version, even when the simulator is off. Existing bookings with a nonzero total start as `UNPAID` and free bookings as `NOT_REQUIRED`. The receipt and history show `paymentStatus`.

Set `DEMO_PAYMENTS_ENABLED=true` in a local demo environment to enable the following routes. The simulator never transfers money. A demo approval is not proof of payment. Confirmation still reserves the seat independently of payment and a decline does not release it.

1. Sign in as the booking owner. Use the booking ID from the receipt in `GET /api/bookings/{id}/demo-payment`.
2. POST to the same URL with your CSRF header and JSON such as `{"scenario":"DECLINE","expectedAmountPaise":13000}`. Use the receipt's exact amount. Never enter payment credentials.
3. Retry with `APPROVE` to move from `DEMO_DECLINED` to `DEMO_APPROVED`. Further attempts preserve that approval. Cancelled bookings and mismatched amounts return 409. Free bookings need no attempt.

## Optional Kafka booking confirmations

1. Apply `db/006_booking_outbox.sql` after migration 005.
2. Create the Kafka topic `seatlock.booking-confirmed.v1` or set `BOOKING_EVENTS_TOPIC` to an existing topic.
3. Set `KAFKA_BOOTSTRAP_SERVERS` (default `localhost:9092`) and `BOOKING_EVENTS_ENABLED=true` on the application instances. The default is off. Bookings made while disabled are not backfilled.

The booking transaction inserts one pending row per new confirmation. The publisher polls every two seconds, sends up to 50 rows per pass and deletes each row after broker acknowledgment. During an outage, monitor pending rows with `SELECT count(*) FROM booking_outbox;`. Unsent rows remain for retry.

The record key is the booking ID as text. The JSON value contains `bookingId`, `seatId`, `amountPaise` and `bookedAt`. Delivery is at least once. Concurrent publishers or a crash after acknowledgment can produce duplicates. Consumers should deduplicate by booking ID. A confirmation does not indicate payment.

## Confirmation consumer

Before enabling Kafka, apply `db/007_booking_inbox.sql` after migration 006 and create a dead-letter topic named after the source topic with `.DLT` appended. The default is `seatlock.booking-confirmed.v1.DLT`. Grant the application read access to the source and write access to both topics.

With `BOOKING_EVENTS_ENABLED=true`, the consumer group `seatlock-confirmation-inbox-v1` stores each booking confirmation once in `booking_inbox`. Identical redeliveries are safe. A malformed payload, a mismatched key or conflicting details for the same ID go directly to the dead-letter topic. Transient database failures get two retries one second apart before dead-letter delivery.

Inspect the failed record and its exception headers before replaying it. Correct the cause, then republish the original valid confirmation to the source topic with the booking ID as its key. The consumer does not create bookings or change payment status.

## Health and metrics

- `GET /actuator/health/liveness` checks the running application independently of external services.
- `GET /actuator/health/readiness` includes the database and Redis because seat holds require both. Kafka outages do not block readiness. The outbox retains pending events.
- `GET /actuator/prometheus` requires a dedicated bearer token. An unset or blank `PROMETHEUS_SCRAPE_TOKEN` denies scraping. An admin session alone does not grant access.

For a local Prometheus instance, supply a random secret through `PROMETHEUS_SCRAPE_TOKEN` and mount the same value at `/run/secrets/seatlock_scrape_token` in Prometheus. Use `monitoring/prometheus.yml` for a same-host deployment on port 8080. For remote scraping, configure the actual target and HTTPS before sending credentials. Keep secrets outside Git.

The counter `seatlock_bookings_confirmed_total` counts newly committed bookings on each instance, including when Kafka is disabled. Returning an existing receipt does not increment it. The counter resets on process restart. Use `sum(rate(seatlock_bookings_confirmed_total[5m]))` for the recent booking rate per second.

## React frontend

Use Node.js 24 and start the Spring Boot API on port 8080. From the repository root run

```sh
cd frontend
npm ci
npm run dev
```

Open the local URL printed by Vite. The event guide loads eight upcoming events per page and displays times in IST. Development and preview requests under `/api` go to `http://127.0.0.1:8080`. For production, serve `frontend/dist` and route `/api` to Spring Boot on the same origin.

Run `npm test` for the API client tests and `npm run build` for type checking and the production bundle.

### Account and event details

Choose **Sign in** to log in or create an account. Registration requires a password of 12–128 characters. Sign in after registration. **My account** shows the current email and lets you sign out. The browser uses the Spring session cookie and requests a new CSRF token before each account action.

Choose **View details** on any listed event for its date, time in IST, venue and available seat count. **Refresh seats** checks the latest count. Viewing availability does not place a hold.

### Choose a seat and check out

Sign in, open **View details**, select one available seat and choose **Hold seat**. The countdown uses the expiry timestamp returned by Spring Boot. Closing and reopening the event in the same page resumes an active hold. Reloading the browser clears the local view but the server holds the seat until its deadline.

Review the seat price, fee and total before choosing **Confirm booking**. The confirmation includes the quoted total in paise. If the price changes, refresh the quote and review the new amount. An expired hold requires a new selection. The receipt shows the booking ID and payment status. Confirmation does not charge a payment method.

### My bookings

Sign in and choose **My bookings** in the header. The dashboard lists five receipts per page, newest first. Expand a receipt to check the booking date, seat price and fee. Cancelled entries remain in the list.

When the server has `DEMO_PAYMENTS_ENABLED=true`, eligible bookings offer **Simulate decline** and **Simulate approval**. A decline leaves the booking active and allows another attempt. Approval ends the simulation. These controls never collect payment credentials or transfer money.

### Admin dashboard

Sign in with an existing administrator account. The dashboard appears only when the current Spring session has the admin role. Spring Security enforces permissions on the venue, event and seat creation endpoints. Public registration creates customer accounts.

1. Choose **Admin → New venue** to enter a venue and city, or **New event** to select an existing venue.
2. Supply a title and a future start time in Indian Standard Time. Publishing immediately lists the event.
3. Add seats one at a time. Enter a unique label within the event and a rupee price with up to two decimal places. For example, ₹125.50 is saved as 12550 paise.
4. Return to **Events → Manage seats** to review availability or add inventory. Closing the dashboard refreshes the public event guide.

The dashboard uses `GET /api/admin/venues` and `POST /api/admin/venues` for venue selection and creation. All writes require the session CSRF token.

## Project origin

The original [SeatLock project](https://github.com/ShikharKothari0/SeatLock) is maintained by [Shikhar Kothari](https://github.com/ShikharKothari0).

The reference archive for this repository identifies [revision `875a0f2`](https://github.com/ShikharKothari0/SeatLock/tree/875a0f2ff97d78a28f9203eba5421bca47f6decc). See the [upstream commit history](https://github.com/ShikharKothari0/SeatLock/commits/master/) for the original development history and contributor credits.
