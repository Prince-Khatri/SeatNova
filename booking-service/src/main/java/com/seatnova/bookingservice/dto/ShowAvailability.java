package com.seatnova.bookingservice.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

public record ShowAvailability(
        UUID showId,
        UUID screenId,
        LocalDateTime startTime,
        String status,
        BigDecimal basePrice,
        Set<UUID> seatIds
) {
}
