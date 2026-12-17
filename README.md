# SeatLock

SeatLock is a seat-booking system that handles competing requests for the same seats. Its main workflow covers event discovery, temporary seat holds, checkout and booking confirmation.

## Project origin

The original [SeatLock project](https://github.com/ShikharKothari0/SeatLock) is maintained by [Shikhar Kothari](https://github.com/ShikharKothari0).

The reference archive for this repository identifies [revision `875a0f2`](https://github.com/ShikharKothari0/SeatLock/tree/875a0f2ff97d78a28f9203eba5421bca47f6decc). See the [upstream commit history](https://github.com/ShikharKothari0/SeatLock/commits/master/) for the original development history and contributor credits.

## Run the backend

Use Java 21 and Maven. Create a PostgreSQL database named `seatlock` owned by a login role named `seatlock`, or override `DB_URL` and `DB_USER` to use an existing database.

Set `DB_PASSWORD` in your shell or IDE before running `mvn spring-boot:run`. The default JDBC URL is `jdbc:postgresql://localhost:5432/seatlock`. The HTTP port defaults to 8080 and can be changed with `PORT`. Hibernate validates the schema without creating or changing tables.

Run `mvn test` for the startup check. It uses an in-memory H2 database in PostgreSQL compatibility mode and requires no PostgreSQL credentials.
