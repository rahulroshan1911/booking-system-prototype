package com.example.booking.repository;

import com.example.booking.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findByOriginIgnoreCaseAndDestinationIgnoreCase(String origin, String destination);
}
