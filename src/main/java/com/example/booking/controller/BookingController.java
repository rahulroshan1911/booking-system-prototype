package com.example.booking.controller;

import com.example.booking.dto.BookSeatRequest;
import com.example.booking.dto.BookingResponse;
import com.example.booking.entity.Booking;
import com.example.booking.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    /**
     * Books a seat using the pessimistic-locking flow in {@link BookingService}.
     * Fire this concurrently from two clients against the same seatId to see the
     * pessimistic lock in action: one call succeeds (200), the other gets a 409
     * (SeatAlreadyBookedException) once it acquires the lock and finds the seat
     * already taken.
     */
    @PostMapping
    public ResponseEntity<BookingResponse> bookSeat(@Valid @RequestBody BookSeatRequest request) {
        Booking booking = bookingService.bookSeat(request.getSeatId(), request.getPassengerName(), request.getPassengerEmail());
        return ResponseEntity.status(HttpStatus.CREATED).body(new BookingResponse(booking));
    }

    @GetMapping("/{bookingId}")
    public BookingResponse getBooking(@PathVariable Long bookingId) {
        return new BookingResponse(bookingService.getBooking(bookingId));
    }

    @PostMapping("/{bookingId}/cancel")
    public BookingResponse cancelBooking(@PathVariable Long bookingId) {
        return new BookingResponse(bookingService.cancelBooking(bookingId));
    }
}
