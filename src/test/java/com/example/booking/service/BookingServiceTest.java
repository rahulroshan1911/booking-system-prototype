package com.example.booking.service;

import com.example.booking.entity.*;
import com.example.booking.exception.SeatAlreadyBookedException;
import com.example.booking.exception.SeatNotFoundException;
import com.example.booking.repository.BookingRepository;
import com.example.booking.repository.SeatRepository;
import com.example.booking.repository.TripRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Standard single-threaded service tests: happy path booking, rejecting a
 * double-booking attempt on an already-booked seat, and cancellation freeing
 * the seat back up. The multi-threaded proof of the pessimistic lock itself
 * lives in {@link com.example.booking.integration.ConcurrentBookingIT}.
 */
@SpringBootTest
class BookingServiceTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private BookingRepository bookingRepository;

    private Long availableSeatId;
    private Long bookedSeatId;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        seatRepository.deleteAll();
        tripRepository.deleteAll();

        Trip trip = tripRepository.save(new Trip(
                TripType.FLIGHT, "AI-101", "DEL", "BOM",
                LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(1).plusHours(2)));

        Seat available = seatRepository.save(new Seat(trip, "1A", "ECONOMY", SeatStatus.AVAILABLE));
        Seat booked = seatRepository.save(new Seat(trip, "1B", "ECONOMY", SeatStatus.BOOKED));

        availableSeatId = available.getId();
        bookedSeatId = booked.getId();
    }

    @Test
    void booksAnAvailableSeatSuccessfully() {
        Booking booking = bookingService.bookSeat(availableSeatId, "Asha Rao", "asha@example.com");

        assertThat(booking.getId()).isNotNull();
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getSeat().getId()).isEqualTo(availableSeatId);

        Seat reloaded = seatRepository.findById(availableSeatId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(SeatStatus.BOOKED);
    }

    @Test
    void rejectsBookingAnAlreadyBookedSeat() {
        assertThatThrownBy(() -> bookingService.bookSeat(bookedSeatId, "Ravi Kumar", "ravi@example.com"))
                .isInstanceOf(SeatAlreadyBookedException.class);
    }

    @Test
    void rejectsBookingANonexistentSeat() {
        assertThatThrownBy(() -> bookingService.bookSeat(999_999L, "Nobody", "nobody@example.com"))
                .isInstanceOf(SeatNotFoundException.class);
    }

    @Test
    void cancellingABookingReleasesTheSeat() {
        Booking booking = bookingService.bookSeat(availableSeatId, "Asha Rao", "asha@example.com");

        Booking cancelled = bookingService.cancelBooking(booking.getId());

        assertThat(cancelled.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        Seat reloaded = seatRepository.findById(availableSeatId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    void seatCanBeRebookedAfterCancellation() {
        Booking first = bookingService.bookSeat(availableSeatId, "Asha Rao", "asha@example.com");
        bookingService.cancelBooking(first.getId());

        Booking second = bookingService.bookSeat(availableSeatId, "Ravi Kumar", "ravi@example.com");

        assertThat(second.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(second.getPassengerName()).isEqualTo("Ravi Kumar");
    }
}
