package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.service.SeatLockService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Service
public class SeatLockServiceImpl implements SeatLockService {
    private final StringRedisTemplate redisTemplate;
    private final RedisScript<Long> holdSeatsScript;
    private final RedisScript<Long> confirmSeatsScript;
    private final RedisScript<Long> releaseSeatsScript;

    public SeatLockServiceImpl(
            StringRedisTemplate redisTemplate,
            @Qualifier("holdSeatsScript") RedisScript<Long> holdSeatsScript,
            @Qualifier("confirmSeatsScript") RedisScript<Long> confirmSeatsScript,
            @Qualifier("releaseSeatsScript") RedisScript<Long> releaseSeatsScript) {
        this.redisTemplate = redisTemplate;
        this.holdSeatsScript = holdSeatsScript;
        this.confirmSeatsScript = confirmSeatsScript;
        this.releaseSeatsScript = releaseSeatsScript;
    }

    String getKey(UUID showId, UUID seatId){
        return showId + ":" + seatId;
    }

    @Override
    public boolean lockSeats(UUID showId, List<UUID> seatIds, UUID bookingId, Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("Seat hold TTL must be positive");
        }
        Long result = redisTemplate.execute(
                holdSeatsScript,
                keys(showId, seatIds),
                holdValue(bookingId),
                Long.toString(ttl.toMillis())
        );
        return result != null && result == 1;
    }

    @Override
    public boolean releaseSeats(UUID showId, List<UUID> seatIds, UUID bookingId) {
        Long result = redisTemplate.execute(
                releaseSeatsScript,
                keys(showId, seatIds),
                holdValue(bookingId),
                bookedValue(bookingId)
        );
        return result != null && result == 1;
    }

    @Override
    public boolean confirmSeats(UUID showId, List<UUID> seatIds, UUID bookingId) {
        Long result = redisTemplate.execute(
                confirmSeatsScript,
                keys(showId, seatIds),
                holdValue(bookingId),
                bookedValue(bookingId)
        );
        return result != null && result == 1;
    }

    private List<String> keys(UUID showId, List<UUID> seatIds) {
        return seatIds.stream().map(seatId -> getKey(showId, seatId)).toList();
    }

    private String holdValue(UUID bookingId) {
        return "HOLD:" + bookingId;
    }

    private String bookedValue(UUID bookingId) {
        return "BOOKED:" + bookingId;
    }
}