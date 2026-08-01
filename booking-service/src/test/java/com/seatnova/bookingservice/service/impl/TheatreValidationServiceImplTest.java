package com.seatnova.bookingservice.service.impl;

import tools.jackson.databind.ObjectMapper;
import com.seatnova.bookingservice.dto.ShowAvailability;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TheatreValidationServiceImplTest {

    @Test
    void parsesTheatreAvailabilityEndpointContract() throws Exception {
        UUID showId = UUID.randomUUID();
        UUID screenId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();
        String json = """
                {
                  "show": {
                    "id": "%s",
                    "startTime": "2099-08-01T18:30:00",
                    "status": "ACTIVE",
                    "basePrice": 350.00
                  },
                  "screen": {"id": "%s", "name": "Screen 1", "totalSeats": 1},
                  "seats": [{"id": "%s", "status": "AVAILABLE", "price": 350.00}]
                }
                """.formatted(showId, screenId, seatId);
        TheatreValidationServiceImpl service =
                new TheatreValidationServiceImpl(WebClient.builder());

        ShowAvailability availability = service.parseAvailability(
                new ObjectMapper().readTree(json),
                showId
        );

        assertEquals(showId, availability.showId());
        assertEquals(screenId, availability.screenId());
        assertEquals(0, availability.basePrice().compareTo(new java.math.BigDecimal("350.00")));
        assertTrue(availability.seatIds().contains(seatId));
    }
}
