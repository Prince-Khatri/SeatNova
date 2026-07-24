package com.seatnova.bookingservice.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class SeatLockServiceImplTest {

    @Test
    void usesTheatreServiceShowSeatKeyContract() {
        @SuppressWarnings("unchecked")
        RedisScript<Long> script = mock(RedisScript.class);
        SeatLockServiceImpl service = new SeatLockServiceImpl(
                mock(StringRedisTemplate.class),
                script,
                script,
                script
        );
        UUID showId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();

        assertEquals(showId + ":" + seatId, service.getKey(showId, seatId));
    }
}
