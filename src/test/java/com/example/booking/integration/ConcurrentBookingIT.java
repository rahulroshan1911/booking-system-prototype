package com.example.booking.integration;

import com.example.booking.entity.*;
import com.example.booking.exception.SeatAlreadyBookedException;
import com.example.booking.repository.BookingRepository;
import com.example.booking.repository.SeatRepository;
import com.example.booking.repository.TripRepository;
import com.example.booking.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * THIS is the test that actually proves the "pessimistic booking" concept works:
 * many threads race to book the SAME seat concurrently. With the pessimistic
 * SELECT ... FOR UPDATE lock in SeatRepository#findByIdForUpdate, exactly one
 * thread must win regardless of how many threads race, and the losers must all
 * fail cleanly with SeatAlreadyBookedException rather than corrupting the seat
 * state or double-booking it.
 *
 * Runs against a real local PostgreSQL database (see src/test/resources/application.yml
 * and README.md), so this exercises PostgreSQL's actual SELECT ... FOR UPDATE
 * row-locking behavior directly, not an approximation of it.
 *
 * Includes a second scenario, {@link #allHundredThreadsSucceedWhenBookingHundredDistinctSeatsConcurrently()},
 * which books 100 distinct seats with 100 concurrent threads (one seat per thread,
 * no contention) to show the flip side: pessimistic row locks serialize access
 * PER ROW, not globally, so unrelated bookings proceed fully in parallel.
 */
@SpringBootTest
class ConcurrentBookingIT {

    private static final int NUM_THREADS = 20;
    private static final int LARGE_SCALE_SEAT_COUNT = 100;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        seatRepository.deleteAll();
        tripRepository.deleteAll();
    }

    @Test
    void onlyOneThreadWinsWhenManyThreadsRaceForTheSameSeat() throws InterruptedException {
        Trip trip = tripRepository.save(new Trip(
                TripType.TRAIN, "12951", "NDLS", "BCT",
                LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(2).plusHours(16)));

        Seat seat = seatRepository.save(new Seat(trip, "S1-23", "SLEEPER", SeatStatus.AVAILABLE));
        Long contestedSeatId = seat.getId();

        ExecutorService executor = Executors.newFixedThreadPool(NUM_THREADS);
        CountDownLatch readyLatch = new CountDownLatch(NUM_THREADS);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(NUM_THREADS);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);
        AtomicInteger unexpectedErrorCount = new AtomicInteger(0);
        List<Future<?>> futures = new CopyOnWriteArrayList<>();

        for (int i = 0; i < NUM_THREADS; i++) {
            final int passengerIndex = i;
            Future<?> future = executor.submit(() -> {
                try {
                    readyLatch.countDown();
                    // All threads wait here so they hit bookSeat() at (as close to)
                    // the same instant as possible, maximizing lock contention.
                    startLatch.await();

                    bookingService.bookSeat(contestedSeatId,
                            "Passenger-" + passengerIndex,
                            "passenger" + passengerIndex + "@example.com");
                    successCount.incrementAndGet();
                } catch (SeatAlreadyBookedException e) {
                    rejectedCount.incrementAndGet();
                } catch (Exception e) {
                    unexpectedErrorCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
            futures.add(future);
        }

        readyLatch.await(10, TimeUnit.SECONDS);
        startLatch.countDown(); // release all threads at once
        boolean completed = doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).as("all booking threads should finish within the timeout").isTrue();
        assertThat(unexpectedErrorCount.get())
                .as("no thread should fail with anything other than SeatAlreadyBookedException")
                .isZero();

        // The core assertion: exactly one winner, everyone else cleanly rejected.
        assertThat(successCount.get()).as("exactly one thread should win the seat").isEqualTo(1);
        assertThat(rejectedCount.get()).as("all other threads should be rejected").isEqualTo(NUM_THREADS - 1);

        // And the persisted state agrees: exactly one CONFIRMED booking for this seat.
        List<Booking> bookings = bookingRepository.findAll();
        long confirmedForSeat = bookings.stream()
                .filter(b -> b.getSeat().getId().equals(contestedSeatId))
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .count();
        assertThat(confirmedForSeat).isEqualTo(1);

        Seat finalSeatState = seatRepository.findById(contestedSeatId).orElseThrow();
        assertThat(finalSeatState.getStatus()).isEqualTo(SeatStatus.BOOKED);
    }

    /**
     * A different (and arguably more realistic) concurrency scenario than the one
     * above: instead of many threads fighting over ONE seat, this simulates a
     * flight/train going on sale with 100 seats and exactly 100 passengers hitting
     * "book" at the same moment, each for a DIFFERENT seat (thread i books seat i).
     *
     * There's no contention on any individual seat row here - every thread locks a
     * distinct row via SeatRepository#findByIdForUpdate - so unlike the single-seat
     * test above, ALL 100 threads are expected to succeed. This is exactly the
     * behavior you want from row-level pessimistic locking: it serializes access
     * PER ROW, not globally, so unrelated bookings can proceed fully in parallel
     * and only genuinely conflicting requests (two people, same seat) ever block
     * each other.
     *
     * This also stresses the connection pool and transaction manager under load
     * (100 concurrent REQUIRES_NEW transactions), which the single-seat test does
     * not really exercise since only one of those transactions ever does real work
     * at a time.
     */
    @Test
    void allHundredThreadsSucceedWhenBookingHundredDistinctSeatsConcurrently() throws InterruptedException {
        Trip trip = tripRepository.save(new Trip(
                TripType.FLIGHT, "AI-909", "DEL", "BOM",
                LocalDateTime.now().plusDays(5), LocalDateTime.now().plusDays(5).plusHours(2)));

        List<Long> seatIds = new CopyOnWriteArrayList<>();
        for (int i = 0; i < LARGE_SCALE_SEAT_COUNT; i++) {
            Seat seat = seatRepository.save(new Seat(trip, "SEAT-" + i, "ECONOMY", SeatStatus.AVAILABLE));
            seatIds.add(seat.getId());
        }

        ExecutorService executor = Executors.newFixedThreadPool(LARGE_SCALE_SEAT_COUNT);
        CountDownLatch readyLatch = new CountDownLatch(LARGE_SCALE_SEAT_COUNT);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(LARGE_SCALE_SEAT_COUNT);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger unexpectedErrorCount = new AtomicInteger(0);
        List<String> unexpectedErrorMessages = new CopyOnWriteArrayList<>();

        for (int i = 0; i < LARGE_SCALE_SEAT_COUNT; i++) {
            final int passengerIndex = i;
            final Long seatId = seatIds.get(i);
            executor.submit(() -> {
                try {
                    readyLatch.countDown();
                    // All 100 threads wait here so they all hit bookSeat() at
                    // (as close to) the same instant as possible.
                    startLatch.await();

                    bookingService.bookSeat(seatId,
                            "Passenger-" + passengerIndex,
                            "passenger" + passengerIndex + "@example.com");
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    // Every seat here is distinct, so - unlike the single-seat test -
                    // NO exception is expected. Any failure (lock timeout, deadlock,
                    // constraint violation, etc.) is a genuine bug to investigate.
                    unexpectedErrorCount.incrementAndGet();
                    unexpectedErrorMessages.add(passengerIndex + " -> seat " + seatId + ": " + e);
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await(10, TimeUnit.SECONDS);
        startLatch.countDown(); // release all 100 threads at once
        boolean completed = doneLatch.await(60, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(completed).as("all 100 booking threads should finish within the timeout").isTrue();
        assertThat(unexpectedErrorMessages)
                .as("no thread booking a distinct seat should ever fail")
                .isEmpty();
        assertThat(unexpectedErrorCount.get()).isZero();

        // The core assertion: since every thread booked a different seat, every
        // single one of them should succeed - full parallelism, zero contention.
        assertThat(successCount.get())
                .as("all %d threads should successfully book their own distinct seat", LARGE_SCALE_SEAT_COUNT)
                .isEqualTo(LARGE_SCALE_SEAT_COUNT);

        // Cross-check against persisted state: exactly 100 confirmed bookings,
        // one per seat, and no seat left AVAILABLE or double-booked.
        List<Booking> bookings = bookingRepository.findAll();
        long confirmedCount = bookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .count();
        assertThat(confirmedCount).isEqualTo(LARGE_SCALE_SEAT_COUNT);

        List<Seat> allSeats = seatRepository.findByTripIdOrderBySeatNumberAsc(trip.getId());
        assertThat(allSeats).hasSize(LARGE_SCALE_SEAT_COUNT);
        assertThat(allSeats).allSatisfy(seat ->
                assertThat(seat.getStatus()).as("seat %s should be BOOKED", seat.getSeatNumber())
                        .isEqualTo(SeatStatus.BOOKED));

        // And every seat maps to exactly one confirmed booking - no seat booked twice.
        long distinctBookedSeatIds = bookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .map(b -> b.getSeat().getId())
                .distinct()
                .count();
        assertThat(distinctBookedSeatIds).isEqualTo(LARGE_SCALE_SEAT_COUNT);
    }
}
