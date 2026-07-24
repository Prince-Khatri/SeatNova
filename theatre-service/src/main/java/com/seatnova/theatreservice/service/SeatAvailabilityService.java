package com.seatnova.theatreservice.service;

import com.seatnova.theatreservice.entity.Seat;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeatAvailabilityService {

    static final String AVAILABLE = "AVAILABLE";

    private final StringRedisTemplate redisTemplate;

    public void initializeSeats(UUID showId, Collection<Seat> seats) {
        for (Seat seat : seats) {
            redisTemplate.opsForValue().setIfAbsent(key(showId, seat.getId()), AVAILABLE);
        }
    }

    static String key(UUID showId, UUID seatId) {
        return showId + ":" + seatId;
    }
}
