package com.example.booking.dto;

import com.example.booking.entity.Seat;
import com.example.booking.entity.SeatStatus;

public class SeatResponse {

    private final Long seatId;
    private final Long tripId;
    private final String seatNumber;
    private final String seatClass;
    private final SeatStatus status;

    public SeatResponse(Seat seat) {
        this.seatId = seat.getId();
        this.tripId = seat.getTrip().getId();
        this.seatNumber = seat.getSeatNumber();
        this.seatClass = seat.getSeatClass();
        this.status = seat.getStatus();
    }

    public Long getSeatId() {
        return seatId;
    }

    public Long getTripId() {
        return tripId;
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
}
