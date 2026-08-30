package com.example.booking.controller;

import com.example.booking.entity.*;
import com.example.booking.repository.BookingRepository;
import com.example.booking.repository.SeatRepository;
import com.example.booking.repository.TripRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class BookingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private BookingRepository bookingRepository;

    private Long seatId;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        seatRepository.deleteAll();
        tripRepository.deleteAll();

        Trip trip = tripRepository.save(new Trip(
                TripType.FLIGHT, "AI-303", "BLR", "HYD",
                LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(3).plusHours(1)));
        Seat seat = seatRepository.save(new Seat(trip, "2C", "ECONOMY", SeatStatus.AVAILABLE));
        seatId = seat.getId();
    }

    @Test
    void bookingASeatReturns201WithBookingDetails() throws Exception {
        Map<String, Object> request = Map.of(
                "seatId", seatId,
                "passengerName", "Priya Nair",
                "passengerEmail", "priya@example.com");

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.seatId").value(seatId))
                .andExpect(jsonPath("$.passengerName").value("Priya Nair"))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void bookingAnAlreadyBookedSeatReturns409() throws Exception {
        Map<String, Object> request = Map.of(
                "seatId", seatId,
                "passengerName", "Priya Nair",
                "passengerEmail", "priya@example.com");

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        Map<String, Object> secondRequest = Map.of(
                "seatId", seatId,
                "passengerName", "Rohan Das",
                "passengerEmail", "rohan@example.com");

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(secondRequest)))
                .andExpect(status().isConflict());
    }

    @Test
    void bookingWithMissingFieldsReturns400() throws Exception {
        Map<String, Object> invalidRequest = Map.of("seatId", seatId);

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bookingNonexistentSeatReturns404() throws Exception {
        Map<String, Object> request = Map.of(
                "seatId", 999999,
                "passengerName", "Nobody",
                "passengerEmail", "nobody@example.com");

        mockMvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound());
    }
}
