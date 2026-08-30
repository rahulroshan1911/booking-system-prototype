-- ============================================================================
-- Pessimistic Booking Prototype - Schema (PostgreSQL)
-- ============================================================================
-- Run this against a fresh database, e.g.:
--   createdb booking_db
--   psql -d booking_db -f sql/01_schema.sql
--   psql -d booking_db -f sql/02_mock_data.sql
--
-- The application's application.yml uses spring.jpa.hibernate.ddl-auto=validate,
-- so this script (not Hibernate) is the single source of truth for the schema.
-- ============================================================================

DROP TABLE IF EXISTS booking CASCADE;
DROP TABLE IF EXISTS seat CASCADE;
DROP TABLE IF EXISTS trip CASCADE;

CREATE TABLE trip (
    id              BIGSERIAL PRIMARY KEY,
    trip_type       VARCHAR(20)  NOT NULL CHECK (trip_type IN ('FLIGHT', 'TRAIN')),
    code            VARCHAR(20)  NOT NULL,
    origin          VARCHAR(100) NOT NULL,
    destination     VARCHAR(100) NOT NULL,
    departure_time  TIMESTAMP    NOT NULL,
    arrival_time    TIMESTAMP    NOT NULL
);

CREATE TABLE seat (
    id           BIGSERIAL PRIMARY KEY,
    trip_id      BIGINT      NOT NULL REFERENCES trip(id) ON DELETE CASCADE,
    seat_number  VARCHAR(10) NOT NULL,
    seat_class   VARCHAR(20) NOT NULL,
    status       VARCHAR(20) NOT NULL CHECK (status IN ('AVAILABLE', 'BOOKED')),
    version      BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_seat_trip_seat_number UNIQUE (trip_id, seat_number)
);

-- This index is what makes "SELECT ... FOR UPDATE WHERE id = ?" (the pessimistic
-- lock query in SeatRepository) cheap: it's a direct primary-key lookup, so the
-- row lock is acquired instantly without a table scan.
CREATE INDEX idx_seat_trip_id ON seat(trip_id);
CREATE INDEX idx_seat_status ON seat(status);

CREATE TABLE booking (
    id               BIGSERIAL PRIMARY KEY,
    seat_id          BIGINT       NOT NULL REFERENCES seat(id),
    passenger_name   VARCHAR(150) NOT NULL,
    passenger_email  VARCHAR(150) NOT NULL,
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    booked_at        TIMESTAMP    NOT NULL,
    cancelled_at     TIMESTAMP
);

CREATE INDEX idx_booking_seat_id ON booking(seat_id);
CREATE INDEX idx_booking_status ON booking(status);

-- Demonstrates the intended invariant: at most one CONFIRMED booking per seat.
-- (Application-level pessimistic locking is what actually enforces this at
-- write-time; this partial unique index is an extra safety net directly in
-- the database in case a caller ever bypasses the service layer.)
CREATE UNIQUE INDEX uk_one_confirmed_booking_per_seat
    ON booking(seat_id)
    WHERE status = 'CONFIRMED';
