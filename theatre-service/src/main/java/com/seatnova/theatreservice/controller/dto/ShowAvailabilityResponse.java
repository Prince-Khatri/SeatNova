package com.seatnova.theatreservice.controller.dto;

import com.seatnova.theatreservice.entity.SeatType;
import com.seatnova.theatreservice.entity.ShowStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record ShowAvailabilityResponse(
        ShowDetails show,
        ScreenDetails screen,
        TheatreDetails theatre,
        List<SeatAvailability> seats
) {
    public record ShowDetails(
            UUID id,
            UUID movieId,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String language,
            ShowStatus status,
            BigDecimal basePrice
    ) {
    }

    public record ScreenDetails(UUID id, String name, Integer totalSeats) {
    }

    public record TheatreDetails(UUID id, String name, String city, String address) {
    }

    public record SeatAvailability(
            UUID id,
            String rowLabel,
            Integer seatNumber,
            SeatType seatType,
            String status,
            BigDecimal price
    ) {
    }
}
