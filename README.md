undefined
## Optional demo payments

Apply `db/005_demo_payment.sql` after migration 004 before starting this version, even when the simulator is off. Existing bookings with a nonzero total start as `UNPAID` and free bookings as `NOT_REQUIRED`. The receipt and history show `paymentStatus`.

Set `DEMO_PAYMENTS_ENABLED=true` in a local demo environment to enable the following routes. The simulator never transfers money. A demo approval is not proof of payment. Confirmation still reserves the seat independently of payment and a decline does not release it.

1. Sign in as the booking owner. Use the booking ID from the receipt in `GET /api/bookings/{id}/demo-payment`.
2. POST to the same URL with your CSRF header and JSON such as `{"scenario":"DECLINE","expectedAmountPaise":13000}`. Use the receipt's exact amount. Never enter payment credentials.
3. Retry with `APPROVE` to move from `DEMO_DECLINED` to `DEMO_APPROVED`. Further attempts preserve that approval. Cancelled bookings and mismatched amounts return 409. Free bookings need no attempt.
