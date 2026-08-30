package com.example.booking.entity;

import javax.persistence.*;

/**
 * One bookable seat on a trip.
 *
 * This is the row that gets pessimistically locked (SELECT ... FOR UPDATE) during
 * booking: whichever transaction locks it first sees an up-to-date {@code status}
 * and any concurrent transaction trying to lock the same row blocks at the database
 * level until the first transaction commits or rolls back. That is the core
 * "pessimistic booking" mechanic this prototype demonstrates.
 *
 * The {@code version} column additionally enables optimistic-locking style
 * conflict detection as a defense-in-depth measure, but the primary correctness
 * guarantee here comes from the pessimistic row lock taken in the repository layer.
 */
@Entity
@Table(name = "seat", uniqueConstraints = {
        @UniqueConstraint(name = "uk_seat_trip_seat_number", columnNames = {"trip_id", "seat_number"})
})
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(name = "seat_number", nullable = false, length = 10)
    private String seatNumber;

    @Column(name = "seat_class", nullable = false, length = 20)
    private String seatClass;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SeatStatus status;

    @Version
    @Column(nullable = false)
    private Long version;

    protected Seat() {
        // JPA
    }

    public Seat(Trip trip, String seatNumber, String seatClass, SeatStatus status) {
        this.trip = trip;
        this.seatNumber = seatNumber;
        this.seatClass = seatClass;
        this.status = status;
    }

    public Long getId() {
        return id;
    }

    public Trip getTrip() {
        return trip;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public String getSeatClass() {
        return seatClass;
    }

    public SeatStatus getStatus() {
        return status;
    }

    public void setStatus(SeatStatus status) {
        this.status = status;
    }

    public Long getVersion() {
        return version;
    }
}
