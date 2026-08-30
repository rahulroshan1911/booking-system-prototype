-- ============================================================================
-- Pessimistic Booking Prototype - Mock Data (PostgreSQL)
-- ============================================================================
-- Run after 01_schema.sql:
--   psql -d booking_db -f sql/02_mock_data.sql
-- ============================================================================

-- ---------------------------------------------------------------------------
-- Trips: 3 flights + 2 trains
-- ---------------------------------------------------------------------------
INSERT INTO trip (trip_type, code, origin, destination, departure_time, arrival_time) VALUES
    ('FLIGHT', 'AI-202', 'DEL', 'BOM', TIMESTAMP '2026-09-05 06:30:00', TIMESTAMP '2026-09-05 08:45:00'),
    ('FLIGHT', 'AI-505', 'BLR', 'HYD', TIMESTAMP '2026-09-06 14:00:00', TIMESTAMP '2026-09-06 15:10:00'),
    ('TRAIN',  '12951',  'NDLS', 'BCT', TIMESTAMP '2026-09-05 16:35:00', TIMESTAMP '2026-09-06 08:15:00'),
    ('TRAIN',  '12627',  'BLR',  'MAS', TIMESTAMP '2026-09-07 21:00:00', TIMESTAMP '2026-09-08 05:30:00'),
    ('FLIGHT', 'AI-909', 'DEL', 'BOM', TIMESTAMP '2026-09-10 09:00:00', TIMESTAMP '2026-09-10 11:15:00');

-- ---------------------------------------------------------------------------
-- Seats for trip 1 (AI-202, DEL -> BOM): 6 seats, 2 pre-booked
-- ---------------------------------------------------------------------------
INSERT INTO seat (trip_id, seat_number, seat_class, status, version) VALUES
    (1, '1A', 'BUSINESS', 'AVAILABLE', 0),
    (1, '1B', 'BUSINESS', 'BOOKED',    0),
    (1, '2A', 'ECONOMY',  'AVAILABLE', 0),
    (1, '2B', 'ECONOMY',  'AVAILABLE', 0),
    (1, '2C', 'ECONOMY',  'BOOKED',    0),
    (1, '2D', 'ECONOMY',  'AVAILABLE', 0);

-- ---------------------------------------------------------------------------
-- Seats for trip 2 (AI-505, BLR -> HYD): 4 seats, all available
-- ---------------------------------------------------------------------------
INSERT INTO seat (trip_id, seat_number, seat_class, status, version) VALUES
    (2, '1A', 'BUSINESS', 'AVAILABLE', 0),
    (2, '3A', 'ECONOMY',  'AVAILABLE', 0),
    (2, '3B', 'ECONOMY',  'AVAILABLE', 0),
    (2, '3C', 'ECONOMY',  'AVAILABLE', 0);

-- ---------------------------------------------------------------------------
-- Seats for trip 3 (12951, NDLS -> BCT): 5 sleeper berths, 1 pre-booked
-- This is the seat most useful for a manual pessimistic-locking demo: try
-- booking S1-23 from two concurrent psql/API sessions at once.
-- ---------------------------------------------------------------------------
INSERT INTO seat (trip_id, seat_number, seat_class, status, version) VALUES
    (3, 'S1-21', 'SLEEPER', 'AVAILABLE', 0),
    (3, 'S1-22', 'SLEEPER', 'BOOKED',    0),
    (3, 'S1-23', 'SLEEPER', 'AVAILABLE', 0),
    (3, 'S1-24', 'SLEEPER', 'AVAILABLE', 0),
    (3, 'S1-25', 'SLEEPER', 'AVAILABLE', 0);

-- ---------------------------------------------------------------------------
-- Seats for trip 4 (12627, BLR -> MAS): 3 seats, all available
-- ---------------------------------------------------------------------------
INSERT INTO seat (trip_id, seat_number, seat_class, status, version) VALUES
    (4, 'S2-11', 'SLEEPER', 'AVAILABLE', 0),
    (4, 'S2-12', 'SLEEPER', 'AVAILABLE', 0),
    (4, 'S2-13', 'SLEEPER', 'AVAILABLE', 0);

-- ---------------------------------------------------------------------------
-- Seats for trip 5 (AI-909, DEL -> BOM): 100 economy seats, all AVAILABLE.
--
-- Purpose-built for manually testing the "100 seats, 100 concurrent
-- passengers" scenario against the REAL running app (mvn spring-boot:run),
-- as the equivalent of ConcurrentBookingIT#allHundredThreadsSucceedWhenBookingHundredDistinctSeatsConcurrently
-- but driven over HTTP instead of in-process threads. See
-- sql/04_bulk_booking_demo.sh for a script that fires 100 concurrent
-- POST /api/bookings requests at these seats.
--
-- generate_series(1, 100) produces seat numbers SEAT-1 .. SEAT-100.
-- ---------------------------------------------------------------------------
INSERT INTO seat (trip_id, seat_number, seat_class, status, version)
SELECT
    5,
    'SEAT-' || i,
    'ECONOMY',
    'AVAILABLE',
    0
FROM generate_series(1, 100) AS i;

-- ---------------------------------------------------------------------------
-- Bookings matching the BOOKED seats above (1B, 2C, S1-22)
-- ---------------------------------------------------------------------------
INSERT INTO booking (seat_id, passenger_name, passenger_email, status, booked_at) VALUES
    ((SELECT id FROM seat WHERE trip_id = 1 AND seat_number = '1B'), 'Asha Rao',   'asha.rao@example.com',   'CONFIRMED', TIMESTAMP '2026-08-20 10:15:00'),
    ((SELECT id FROM seat WHERE trip_id = 1 AND seat_number = '2C'), 'Vikram Shah', 'vikram.shah@example.com', 'CONFIRMED', TIMESTAMP '2026-08-21 09:00:00'),
    ((SELECT id FROM seat WHERE trip_id = 3 AND seat_number = 'S1-22'), 'Meera Iyer', 'meera.iyer@example.com', 'CONFIRMED', TIMESTAMP '2026-08-22 18:30:00');

-- ---------------------------------------------------------------------------
-- Sanity check queries (informational only)
-- ---------------------------------------------------------------------------
-- SELECT t.code, s.seat_number, s.status FROM seat s JOIN trip t ON t.id = s.trip_id ORDER BY t.id, s.seat_number;
-- SELECT * FROM booking;
-- SELECT count(*) FROM seat WHERE trip_id = 5;  -- should be 100
-- SELECT count(*) FROM seat WHERE trip_id = 5 AND status = 'AVAILABLE';  -- should be 100 before the demo, 0 after
