package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.config.RedisConfig;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RedisSeatHoldIT {

    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
                    .withExposedPorts(6379);

    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;
    private static SeatLockServiceImpl seatLocks;

    @BeforeAll
    static void startRedis() {
        REDIS.start();
        connectionFactory = new LettuceConnectionFactory(
                REDIS.getHost(),
                REDIS.getMappedPort(6379));
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();

        RedisConfig scripts = new RedisConfig();
        seatLocks = new SeatLockServiceImpl(
                redis,
                scripts.holdSeatsScript(),
                scripts.confirmSeatsScript(),
                scripts.releaseSeatsScript());
    }

    @AfterAll
    static void stopRedis() {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
        REDIS.stop();
    }

    @Test
    void holdIsAtomicAndPaymentConfirmationMakesSeatsDurablyBooked() {
        UUID showId = UUID.randomUUID();
        List<UUID> seats = List.of(UUID.randomUUID(), UUID.randomUUID());
        UUID winningBooking = UUID.randomUUID();
        UUID competingBooking = UUID.randomUUID();

        assertThat(seatLocks.lockSeats(showId, seats, winningBooking, Duration.ofMinutes(10)))
                .isTrue();
        assertThat(seatLocks.lockSeats(showId, seats, competingBooking, Duration.ofMinutes(10)))
                .isFalse();

        assertThat(seatLocks.confirmSeats(showId, seats, winningBooking)).isTrue();
        assertThat(redis.opsForValue().get(showId + ":" + seats.getFirst()))
                .isEqualTo("BOOKED:" + winningBooking);
        assertThat(seatLocks.releaseSeats(showId, seats, competingBooking)).isFalse();
    }
}
