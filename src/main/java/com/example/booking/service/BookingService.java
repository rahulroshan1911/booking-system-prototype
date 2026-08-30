package com.example.booking.service;

import com.example.booking.entity.Booking;
import com.example.booking.entity.Seat;
import com.example.booking.entity.SeatStatus;
import com.example.booking.exception.BookingNotFoundException;
import com.example.booking.exception.SeatAlreadyBookedException;
import com.example.booking.exception.SeatLockTimeoutException;
import com.example.booking.exception.SeatNotFoundException;
import com.example.booking.repository.BookingRepository;
import com.example.booking.repository.SeatRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.PessimisticLockException;
import javax.persistence.LockTimeoutException;
import java.util.List;

/**
 * Implements "pessimistic booking": we assume two people racing for the same
 * seat is a real and frequent scenario, so we serialize access to a seat's row
 * up front (via a DB-level pessimistic lock) rather than letting both requests
 * proceed and reconciling the conflict after the fact.
 *
 * Flow for {@link #bookSeat}:
 *   1. Open a transaction.
 *   2. SELECT the seat FOR UPDATE (blocks here if another transaction already
 *      holds the lock on this seat row; waits up to the configured lock timeout).
 *   3. Once the lock is acquired, re-check the seat's status. Because we're
 *      holding the row lock, this status read is guaranteed fresh — no other
 *      transaction can be mid-flight on this same row.
 *   4. If AVAILABLE: flip to BOOKED and insert the Booking row, still inside
 *      the same transaction/lock.
 *   5. Commit -> lock released -> row visible as BOOKED to everyone else.
 *
 * Whichever thread loses the race blocks in step 2 until the winner commits,
 * then re-reads the row in step 3 and correctly sees BOOKED, throwing
 * SeatAlreadyBookedException instead of double-booking the seat.
 */
@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private final SeatRepository seatRepository;
    private final BookingRepository bookingRepository;

    public BookingService(SeatRepository seatRepository, BookingRepository bookingRepository) {
        this.seatRepository = seatRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Booking bookSeat(Long seatId, String passengerName, String passengerEmail) {
        Seat seat;
        try {
            // Blocks here (up to the lock timeout) if another transaction holds
            // this seat's row lock. This is the pessimistic-locking checkpoint.
            seat = seatRepository.findByIdForUpdate(seatId)
                    .orElseThrow(() -> new SeatNotFoundException(seatId));
        } catch (PessimisticLockException | LockTimeoutException e) {
            log.warn("Could not acquire pessimistic lock for seat {}: {}", seatId, e.getMessage());
            throw new SeatLockTimeoutException(seatId, e);
        }

        if (seat.getStatus() == SeatStatus.BOOKED) {
            log.info("Seat {} already booked - rejecting duplicate booking attempt", seatId);
            throw new SeatAlreadyBookedException(seatId);
        }

        seat.setStatus(SeatStatus.BOOKED);
        seatRepository.save(seat);

        Booking booking = new Booking(seat, passengerName, passengerEmail);
        Booking saved = bookingRepository.save(booking);
        log.info("Seat {} booked by {} (bookingId={})", seatId, passengerName, saved.getId());
        return saved;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Booking cancelBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));

        // Lock the seat row here too, so a cancellation can't race with a
        // concurrent booking attempt on the same seat.
        Seat seat = seatRepository.findByIdForUpdate(booking.getSeat().getId())
                .orElseThrow(() -> new SeatNotFoundException(booking.getSeat().getId()));

        booking.cancel();
        seat.setStatus(SeatStatus.AVAILABLE);
        seatRepository.save(seat);

        log.info("Booking {} cancelled, seat {} released", bookingId, seat.getId());
        return booking;
    }

    @Transactional(readOnly = true)
    public List<Seat> getSeatsForTrip(Long tripId) {
        return seatRepository.findByTripIdOrderBySeatNumberAsc(tripId);
    }

    @Transactional(readOnly = true)
    public List<Seat> getAvailableSeatsForTrip(Long tripId) {
        return seatRepository.findByTripIdAndStatus(tripId, SeatStatus.AVAILABLE);
    }

    @Transactional(readOnly = true)
    public Booking getBooking(Long bookingId) {
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
    }
}
