package com.seatnova.bookingservice.service;

import com.seatnova.bookingservice.dto.ShowAvailability;

import java.util.UUID;

public interface TheatreValidationService {
    ShowAvailability getAvailability(UUID showId);
}
