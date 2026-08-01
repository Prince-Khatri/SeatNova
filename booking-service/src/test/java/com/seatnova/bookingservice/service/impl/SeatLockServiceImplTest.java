package com.seatnova.bookingservice.service.impl;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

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

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void passesHoldTtlToLuaInMilliseconds() {
        RedisScript<Long> script = mock(RedisScript.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        SeatLockServiceImpl service = new SeatLockServiceImpl(redisTemplate, script, script, script);
        UUID showId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenReturn(1L);

        service.lockSeats(showId, List.of(seatId), bookingId, Duration.ofMinutes(10));

        verify(redisTemplate).execute(
                eq(script),
                eq(List.of(showId + ":" + seatId)),
                eq("HOLD:" + bookingId),
                eq("600000")
        );
    }
}
