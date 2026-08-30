package com.example.booking.dto;

import com.example.booking.entity.Booking;
import com.example.booking.entity.BookingStatus;

import java.time.LocalDateTime;

public class BookingResponse {

    private final Long bookingId;
    private final Long seatId;
    private final String seatNumber;
    private final String passengerName;
    private final String passengerEmail;
    private final BookingStatus status;
    private final LocalDateTime bookedAt;

    public BookingResponse(Booking booking) {
        this.bookingId = booking.getId();
        this.seatId = booking.getSeat().getId();
        this.seatNumber = booking.getSeat().getSeatNumber();
        this.passengerName = booking.getPassengerName();
        this.passengerEmail = booking.getPassengerEmail();
        this.status = booking.getStatus();
        this.bookedAt = booking.getBookedAt();
    }

    public Long getBookingId() {
        return bookingId;
    }

    public Long getSeatId() {
        return seatId;
    }

    public String getSeatNumber() {
        return seatNumber;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public String getPassengerEmail() {
        return passengerEmail;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public LocalDateTime getBookedAt() {
        return bookedAt;
    }
}
