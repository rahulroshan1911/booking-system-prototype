# Pessimistic Booking Prototype

A small Spring Boot service that demonstrates **pessimistic locking** for the
classic "two people trying to book the same seat" problem, using an
airline/train seat-booking domain as the example.

## The concept

When two requests try to book the same seat at (nearly) the same time, you
need to guarantee exactly one of them wins and the other is told the seat is
gone — never both succeeding (double-booking) and never a lost update.

**Pessimistic locking** solves this by assuming conflicts are common and
preventing them up front: before touching a seat, a transaction takes an
exclusive **row lock** on it (`SELECT ... FOR UPDATE`). Any other transaction
trying to lock the same row simply **blocks at the database level** until the
first one finishes (commits or rolls back). Whoever gets the lock first
re-checks the seat's status while holding the lock — guaranteed fresh, since
no one else can be mid-update on that row — and only then decides to book it
or reject the request.

This is the opposite philosophy from **optimistic locking** (`@Version` /
`If-Match` style), which lets both transactions proceed and only detects the
conflict when one of them tries to commit with a stale version. Optimistic
locking scales better under low contention but wastes work and requires
retry logic under high contention (e.g. a popular flight going on sale).
Pessimistic locking trades some throughput for simplicity and a guarantee
that no wasted work happens — appropriate for something like "the very
last seat on a plane," which is exactly the scenario this prototype models.

Where it happens in this codebase:

- `SeatRepository#findByIdForUpdate` — the JPA query annotated
  `@Lock(LockModeType.PESSIMISTIC_WRITE)`, which is what makes Hibernate emit
  `SELECT ... FOR UPDATE`.
- `BookingService#bookSeat` — calls that locking query first, then checks
  seat status, then books, all inside one transaction
  (`@Transactional(propagation = REQUIRES_NEW)`).
- `sql/03_manual_lock_demo.sql` — a walkthrough to watch the actual row lock
  block a second `psql` session in real time.
- `ConcurrentBookingIT` — a JUnit test that fires 20 threads at the same seat
  simultaneously and asserts exactly one booking wins.

## Tech stack

- Java 11, Spring Boot 2.7 (spring-boot-starter-web, spring-boot-starter-data-jpa, spring-boot-starter-validation)
- PostgreSQL (runtime/production datasource)
- H2 in PostgreSQL-compatibility mode (test datasource only — fast, no external DB needed to run `mvn test`)
- JUnit 5 + Spring Boot Test + MockMvc + AssertJ

## Project layout

```
src/main/java/com/example/booking/
  entity/        Trip, Seat, Booking, enums
  repository/    Spring Data JPA repos (SeatRepository has the pessimistic lock query)
  service/       BookingService (the locking flow), TripService
  controller/    REST endpoints
  dto/           Request/response payloads
  exception/     Domain exceptions + @RestControllerAdvice mapping to HTTP statuses
src/test/java/com/example/booking/
  service/       BookingServiceTest - single-threaded happy/edge-case tests
  controller/    BookingControllerTest - MockMvc HTTP-level tests
  integration/   ConcurrentBookingIT - the multithreaded proof of the lock
sql/
  01_schema.sql              CREATE TABLE statements
  02_mock_data.sql           Sample trips/seats/bookings for manual testing
                              (including a 100-seat trip, id 5 / AI-909)
  03_manual_lock_demo.sql    Step-by-step raw-SQL walkthrough of the lock
  04_bulk_booking_demo.sh    Fires 100 concurrent booking requests at the
                              100-seat trip via the real running app's HTTP API
```

## Running against PostgreSQL

1. Create the database and load schema + mock data:
   ```bash
   createdb booking_db
   psql -d booking_db -f sql/01_schema.sql
   psql -d booking_db -f sql/02_mock_data.sql
   ```
2. Update credentials in `src/main/resources/application.yml` if your local
   Postgres user/password differ from `booking_user` / `booking_pass`.
3. Run the app:
   ```bash
   mvn spring-boot:run
   ```

The app uses `spring.jpa.hibernate.ddl-auto=validate`, so the SQL scripts —
not Hibernate — are the source of truth for the schema. Run them before
starting the app.

## Running the tests

Tests connect to the **same local PostgreSQL database** the app uses
(`booking_db`), configured in `src/test/resources/application.yml`. There is
no in-memory fallback database — Postgres must be running and reachable
before you run `mvn test`, and `sql/01_schema.sql` must already be applied
(tests use `ddl-auto: validate`, so they fail fast if the schema doesn't
match the entities).

One-time setup (same as the main app):

```bash
createdb booking_db
psql -d booking_db -f sql/01_schema.sql
```

You don't need to load `sql/02_mock_data.sql` for tests — each test class
cleans up (`deleteAll()`) and inserts its own trips/seats in `@BeforeEach`,
so it doesn't depend on or interfere with your manually-inserted mock data.

Then run:

```bash
mvn test
```

### Confirming tests actually reached Postgres

`DatabaseConnectivityTest` (`src/test/java/.../config/`) exists specifically
to answer "did my tests really connect to Postgres?" — it opens a raw JDBC
connection, prints the database product name/version and JDBC URL, and
fails the test if the product isn't PostgreSQL. Run it on its own to check:

```bash
mvn test -Dtest=DatabaseConnectivityTest
```

You should see console output like:

```
=================================================================
 Connected to database: PostgreSQL 16.x
 JDBC URL:              jdbc:postgresql://localhost:5432/booking_db
=================================================================
```

If Postgres isn't running or the credentials in
`src/test/resources/application.yml` are wrong, **every** `@SpringBootTest`
in the project (not just this one) fails immediately at Spring context
startup with a connection error — you'll see `PSQLException: Connection
refused` or similar in the `mvn test` output, not a passing test suite.

`ConcurrentBookingIT` is the test that proves the pessimistic locking concept
itself — it launches 20 threads against the same seat and asserts exactly
one `CONFIRMED` booking results, with every other thread cleanly rejected
via `SeatAlreadyBookedException`. Running it against real Postgres (rather
than an emulator) means you're seeing PostgreSQL's actual `SELECT ... FOR
UPDATE` row-locking behavior, not an approximation of it.

## API quick reference

| Method | Path                          | Description                          |
|--------|-------------------------------|---------------------------------------|
| GET    | `/api/trips`                  | List all trips (or filter by `origin`/`destination`) |
| GET    | `/api/trips/{id}`              | Get one trip |
| GET    | `/api/trips/{id}/seats`        | List seats for a trip (`?availableOnly=true` to filter) |
| POST   | `/api/bookings`                | Book a seat: `{ "seatId": 1, "passengerName": "...", "passengerEmail": "..." }` |
| GET    | `/api/bookings/{id}`           | Get a booking |
| POST   | `/api/bookings/{id}/cancel`    | Cancel a booking, releasing the seat |

### Manually triggering the race condition via the API

Once the app is running, open two terminals and fire the same booking request
at (almost) the same time — seat id 9 is `S1-23` on trip 3 in the mock data:

```bash
curl -s -X POST localhost:8080/api/bookings \
  -H 'Content-Type: application/json' \
  -d '{"seatId":9,"passengerName":"Passenger A","passengerEmail":"a@example.com"}' &
curl -s -X POST localhost:8080/api/bookings \
  -H 'Content-Type: application/json' \
  -d '{"seatId":9,"passengerName":"Passenger B","passengerEmail":"b@example.com"}' &
wait
```

One request returns `201 Created`; the other returns `409 Conflict`
(`SeatAlreadyBookedException`) — never two `201`s.

### 100 seats, 100 concurrent passengers — the no-contention scenario

Trip id 5 (`AI-909`) in the mock data has 100 distinct `AVAILABLE` seats
(`SEAT-1` .. `SEAT-100`), purpose-built to demo the opposite scenario from
above: 100 passengers booking 100 *different* seats at the same instant.
Since no two requests lock the same row, all 100 should succeed in parallel
— this is `ConcurrentBookingIT#allHundredThreadsSucceedWhenBookingHundredDistinctSeatsConcurrently`
run against the real app over HTTP instead of as an in-process JUnit test:

```bash
chmod +x sql/04_bulk_booking_demo.sh
./sql/04_bulk_booking_demo.sh
```

It looks up the 100 available seat ids on trip 5, fires all 100
`POST /api/bookings` calls concurrently, and reports how many came back
`201 Created` (expect all 100). Reset the trip back to all-`AVAILABLE`
before re-running by reloading the mock data:

```bash
psql -d booking_db -f sql/01_schema.sql
psql -d booking_db -f sql/02_mock_data.sql
```

## Notes on the locking timeout

`javax.persistence.lock.timeout` is set to 5000ms (see `application.yml` and
`SeatRepository`). If a transaction can't acquire the row lock within that
window (e.g. another transaction is stuck holding it), the caller gets a
`SeatLockTimeoutException` mapped to `409 Conflict` instead of hanging
forever — important in a real booking system so one slow transaction can't
freeze out everyone else indefinitely.
