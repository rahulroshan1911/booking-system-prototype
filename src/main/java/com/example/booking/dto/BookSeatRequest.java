package com.example.booking.dto;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;

public class BookSeatRequest {

    @NotNull
    private Long seatId;

    @NotBlank
    private String passengerName;

    @NotBlank
    @Email
    private String passengerEmail;

    public BookSeatRequest() {
    }

    public BookSeatRequest(Long seatId, String passengerName, String passengerEmail) {
        this.seatId = seatId;
        this.passengerName = passengerName;
        this.passengerEmail = passengerEmail;
    }

    public Long getSeatId() {
        return seatId;
    }

    public void setSeatId(Long seatId) {
        this.seatId = seatId;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public String getPassengerEmail() {
        return passengerEmail;
    }

    public void setPassengerEmail(String passengerEmail) {
        this.passengerEmail = passengerEmail;
    }
}
