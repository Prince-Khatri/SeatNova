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
}
