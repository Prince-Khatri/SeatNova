package com.seatnova.theatreservice.service;

import com.seatnova.theatreservice.entity.Seat;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SeatAvailabilityServiceTest {

    @Test
    void initializesShowSeatWithoutOverwritingExistingState() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        UUID showId = UUID.randomUUID();
        Seat seat = new Seat();
        seat.setId(UUID.randomUUID());

        new SeatAvailabilityService(redisTemplate).initializeSeats(showId, List.of(seat));

        String key = showId + ":" + seat.getId();
        verify(valueOperations).setIfAbsent(key, "AVAILABLE");
        assertEquals(key, SeatAvailabilityService.key(showId, seat.getId()));
    }

    @Test
    void returnsRedisStatusAndFailsClosedWhenStatusIsMissing() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        SeatAvailabilityService service = new SeatAvailabilityService(redisTemplate);
        UUID showId = UUID.randomUUID();
        UUID availableSeatId = UUID.randomUUID();
        UUID heldSeatId = UUID.randomUUID();
        UUID bookedSeatId = UUID.randomUUID();
        UUID missingSeatId = UUID.randomUUID();
        when(valueOperations.get(SeatAvailabilityService.key(showId, availableSeatId))).thenReturn("AVAILABLE");
        when(valueOperations.get(SeatAvailabilityService.key(showId, heldSeatId)))
                .thenReturn("HOLD:" + UUID.randomUUID());
        when(valueOperations.get(SeatAvailabilityService.key(showId, bookedSeatId)))
                .thenReturn("BOOKED:" + UUID.randomUUID());

        assertEquals("AVAILABLE", service.getStatus(showId, availableSeatId));
        assertEquals("HELD", service.getStatus(showId, heldSeatId));
        assertEquals("BOOKED", service.getStatus(showId, bookedSeatId));
        assertEquals("UNAVAILABLE", service.getStatus(showId, missingSeatId));
    }
}
