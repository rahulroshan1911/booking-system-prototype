package com.example.booking.controller;

import com.example.booking.dto.SeatResponse;
import com.example.booking.entity.Trip;
import com.example.booking.service.BookingService;
import com.example.booking.service.TripService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;
    private final BookingService bookingService;

    public TripController(TripService tripService, BookingService bookingService) {
        this.tripService = tripService;
        this.bookingService = bookingService;
    }

    @GetMapping
    public List<Trip> listTrips(@RequestParam(required = false) String origin,
                                 @RequestParam(required = false) String destination) {
        if (origin != null && destination != null) {
            return tripService.search(origin, destination);
        }
        return tripService.getAll();
    }

    @GetMapping("/{tripId}")
    public Trip getTrip(@PathVariable Long tripId) {
        return tripService.getTrip(tripId);
    }

    @GetMapping("/{tripId}/seats")
    public List<SeatResponse> getSeats(@PathVariable Long tripId,
                                        @RequestParam(required = false, defaultValue = "false") boolean availableOnly) {
        List<com.example.booking.entity.Seat> seats = availableOnly
                ? bookingService.getAvailableSeatsForTrip(tripId)
                : bookingService.getSeatsForTrip(tripId);
        return seats.stream().map(SeatResponse::new).collect(Collectors.toList());
    }
}
