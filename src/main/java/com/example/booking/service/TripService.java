package com.example.booking.service;

import com.example.booking.entity.Trip;
import com.example.booking.exception.SeatNotFoundException;
import com.example.booking.repository.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class TripService {

    private final TripRepository tripRepository;

    public TripService(TripRepository tripRepository) {
        this.tripRepository = tripRepository;
    }

    @Transactional(readOnly = true)
    public List<Trip> search(String origin, String destination) {
        return tripRepository.findByOriginIgnoreCaseAndDestinationIgnoreCase(origin, destination);
    }

    @Transactional(readOnly = true)
    public Trip getTrip(Long tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() -> new SeatNotFoundException(tripId));
    }

    @Transactional(readOnly = true)
    public List<Trip> getAll() {
        return tripRepository.findAll();
    }
}
