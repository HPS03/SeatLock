# SeatLock deployment guide

[HPS03/SeatLock](https://github.com/HPS03/SeatLock) · Maintained by [Hitesh Pratap Singh](https://github.com/HPS03)

Use this procedure for a private, single-host trial with Docker Compose v2. Run commands from the repository root. The [local setup](../README.md#run-locally-with-docker-compose) explains how to create the initial configuration. The default stack binds to the host loopback interface.

## Before starting

- Record the revision with `git rev-parse HEAD`. For an upgrade, keep the previous revision, images and configuration available for rollback.
- Keep the same Compose project name and working directory across upgrades so Compose reuses the PostgreSQL volume. Run `docker compose ls` to check the project name.
- Keep the real `.env` outside version control. Check for exported shell variables that could override its values.

| Setting | Default | How the stack uses it |
| --- | --- | --- |
| `DB_PASSWORD` | Required | Initializes the database role and authenticates the API. Keep the same value across restarts. |
| `WEB_PORT` | `8080` | Publishes Nginx on 127.0.0.1. Adjust the checks below if changed. |
| `BOOKING_FEE_PAISE` | `0` | Adds a fee to the quote. A value of 500 represents ₹5. |
| `DEMO_PAYMENTS_ENABLED` | `false` | Enables simulated outcomes for testing when set to true. Leave disabled for a shared trial. |

The Compose file sets Redis caching on and Kafka publishing off. It does not start a Kafka broker or Prometheus. The API, database and Redis have no published host ports.

## Validate the release

Run these commands before changing the running stack. Stop if a command fails.

```sh
docker compose config --quiet
docker compose build api web
python scripts/smoke.py
```

The API image build runs Maven packaging and tests. The web image build runs the frontend tests and production build. The smoke test needs Python 3.10+ and starts a separate Compose project with its own temporary database. Look for the final `PASS` message. The test checks that exactly one customer wins a contested hold and that repeated confirmation returns the same receipt.

## Upgrade an existing database

Skip this section for a fresh volume. A new database runs all seven SQL files automatically. Existing databases have no automatic migration history table. Check the last applied script against your release records. If uncertain, inspect the schema before proceeding.

1. Schedule downtime and stop writes with `docker compose stop web api`. Keep the database running.
2. Choose an unused backup filename. The following commands write a binary archive inside the database container before copying it to the host, which also works in Windows PowerShell.

   ```sh
   docker compose exec -T db pg_dump -U seatlock -d seatlock -Fc -f /tmp/seatlock-before.dump
   docker compose exec -T db pg_restore --list /tmp/seatlock-before.dump
   docker compose cp db:/tmp/seatlock-before.dump ../seatlock-before.dump
   ```

3. Protect the archive as private customer data. Test a restore in a separate database before any schema change. Listing the archive only checks its contents.
4. Apply only missing scripts in ascending order. For example, if 006 was the last successful migration, run the following command. If the container has an older checkout mounted, verify the file is present first.

   ```sh
   docker compose exec -T db psql -U seatlock -d seatlock -v ON_ERROR_STOP=1 -f /docker-entrypoint-initdb.d/007_booking_inbox.sql
   ```

5. Record each successful migration. If one fails, inspect the database for partial changes before retrying.

## Start and verify

```sh
docker compose up -d --wait --wait-timeout 180
docker compose ps
curl -fsS http://127.0.0.1:8080/ready
```

In Windows PowerShell use `curl.exe`. Expect HTTP 200 with `"status":"UP"`. This checks Spring readiness, PostgreSQL and Redis. Open the homepage and verify that the catalogue loads. On a fresh trial, follow the [first booking walkthrough](../README.md#make-a-first-booking).

| Symptom | Investigation |
| --- | --- |
| Web returns 502 or 503 | Check `docker compose logs --tail 100 web api` for startup, routing or schema errors. |
| Database authentication fails | Compare the configured password with the role created when the volume was initialized. Preserve the volume. |
| Readiness stays down | Run `docker compose exec redis redis-cli ping` and `docker compose exec db pg_isready -U seatlock -d seatlock`. Expect PONG and accepting connections. |
| Events disappear after an upgrade | Check the project name and volume with `docker compose ls` and `docker volume ls` before creating new data. |
| Metrics return 404 through Nginx | Nginx blocks Actuator. Use a private monitoring path and configure the API scrape token separately. |

## Roll back

Keep writes paused. For a compatible schema, restore the previous checkout and configuration, rebuild or select the retained images, and repeat the readiness and catalogue checks. An API restart ends in-memory sessions, so users may need to sign in again.

If the old application cannot use the upgraded schema, restore the verified backup into a separate database and validate it with the previous release before switching traffic. Reconcile any writes made after the backup. Preserve the current database until recovery is confirmed. Avoid `docker compose down --volumes` on a persistent project.

## Before public access

Keep this setup private until HTTPS, secure session cookies, a restricted application database role, backup recovery and monitoring are configured and tested. The shipped Compose stack uses the database initialization role for the API. The frontend expects same-origin API requests. Route both the UI and `/api/` through the same HTTPS host. Keep management endpoints private. Review session persistence before running multiple API replicas.
