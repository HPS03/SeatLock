undefined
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
