package com.example.booking.exception;

/**
 * Thrown when a seat is found to be already BOOKED at the moment the pessimistic
 * lock is acquired. Because the lock serializes access, this is a reliable
 * "someone else got there first" signal, not a race condition itself.
 */
public class SeatAlreadyBookedException extends RuntimeException {
    public SeatAlreadyBookedException(Long seatId) {
        super("Seat is already booked: id=" + seatId);
    }
}
