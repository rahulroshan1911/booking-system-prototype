package com.example.booking.repository;

import com.example.booking.entity.Seat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import javax.persistence.LockModeType;
import javax.persistence.QueryHint;
import org.springframework.data.jpa.repository.QueryHints;

import java.util.List;
import java.util.Optional;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    /**
     * THE pessimistic-locking call this whole prototype is built around.
     *
     * {@code LockModeType.PESSIMISTIC_WRITE} makes Hibernate append
     * {@code SELECT ... FOR UPDATE} to this query. When transaction A executes this,
     * PostgreSQL places an exclusive row lock on that seat's row. If transaction B
     * concurrently tries to lock the SAME seat row (e.g. two passengers racing for
     * seat 12A), B physically blocks at the database level until A commits or rolls
     * back — it does NOT see a stale/available status and proceed optimistically.
     *
     * This is "pessimistic" in the sense that we assume conflicts WILL happen and
     * prevent them up front by serializing access to the row, rather than allowing
     * both transactions to proceed and detecting the conflict afterwards (which is
     * what optimistic locking via @Version does instead).
     *
     * javax.persistence.lock.timeout bounds how long a transaction will wait for
     * the lock before giving up with a PessimisticLockException, so a stuck/slow
     * transaction can't block everyone else forever.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "javax.persistence.lock.timeout", value = "5000")})
    @Query("select s from Seat s where s.id = :seatId")
    Optional<Seat> findByIdForUpdate(@Param("seatId") Long seatId);

    List<Seat> findByTripIdOrderBySeatNumberAsc(Long tripId);

    List<Seat> findByTripIdAndStatus(Long tripId, com.example.booking.entity.SeatStatus status);
}
