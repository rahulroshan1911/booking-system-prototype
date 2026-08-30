package com.example.booking.exception;

/**
 * Thrown when a booking attempt could not acquire the pessimistic row lock on a
 * seat within the configured timeout because another transaction was holding it.
 * Wraps Hibernate/JPA's PessimisticLockException with a more explicit message
 * for demo purposes.
 */
public class SeatLockTimeoutException extends RuntimeException {
    public SeatLockTimeoutException(Long seatId, Throwable cause) {
        super("Timed out waiting for lock on seat id=" + seatId
                + " - another transaction is currently booking it", cause);
    }
}
