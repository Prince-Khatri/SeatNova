package com.seatnova.theatreservice.service;

import com.seatnova.theatreservice.entity.Seat;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeatAvailabilityService {

    static final String AVAILABLE = "AVAILABLE";

    private final StringRedisTemplate redisTemplate;

    @Value("${spring.data.redis.host:}")
    private String redisHost;

    @Value("${spring.data.redis.port:0}")
    private int redisPort;

    @Value("${spring.data.redis.username:}")
    private String redisUsername;

    @Value("${spring.data.redis.password:}")
    private String redisPassword;

    @Value("${spring.data.redis.ssl.enabled:false}")
    private boolean redisSslEnabled;

    public void initializeSeats(UUID showId, Collection<Seat> seats) {
        for (Seat seat : seats) {
            redisTemplate.opsForValue().setIfAbsent(key(showId, seat.getId()), AVAILABLE);
        }
    }

    public String getStatus(UUID showId, UUID seatId) {
        String status;
        try {
            status = redisTemplate.opsForValue().get(key(showId, seatId));
        } catch (RuntimeException exception) {
            String usernameMode = redisUsername == null || redisUsername.isBlank()
                    ? "empty"
                    : ("default".equals(redisUsername) ? "default" : "non-default");
            // #region agent log
            debugLog("H6,H7,H8", "SeatAvailabilityService.java:50", "Redis runtime configuration metadata",
                    "{\"workingDirectory\":\"" + jsonEscape(System.getProperty("user.dir"))
                            + "\",\"hostConfigured\":" + (redisHost != null && !redisHost.isBlank())
                            + ",\"port\":" + redisPort
                            + ",\"usernameMode\":\"" + usernameMode
                            + "\",\"passwordConfigured\":" + (redisPassword != null && !redisPassword.isBlank())
                            + ",\"passwordLength\":" + (redisPassword == null ? 0 : redisPassword.length())
                            + ",\"sslEnabled\":" + redisSslEnabled
                            + ",\"exception\":\"" + jsonEscape(exception.getClass().getName()) + "\"}");
            // #endregion
            throw exception;
        }
        if (status == null) {
            return "UNAVAILABLE";
        }
        if (status.startsWith("HOLD:")) {
            return "HELD";
        }
        if (status.startsWith("BOOKED:")) {
            return "BOOKED";
        }
        return status;
    }

    static String key(UUID showId, UUID seatId) {
        return showId + ":" + seatId;
    }

    private static void debugLog(String hypothesisId, String location, String message, String data) {
        String payload = "{\"sessionId\":\"8efa2e\",\"runId\":\"credential-check\",\"hypothesisId\":\""
                + hypothesisId + "\",\"location\":\"" + location + "\",\"message\":\"" + message
                + "\",\"data\":" + data + ",\"timestamp\":" + System.currentTimeMillis() + "}\n";
        try {
            Files.writeString(Path.of("/Users/prince-khatri/Documents/Learning/seatnova/.cursor/debug-8efa2e.log"),
                    payload, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    private static String jsonEscape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
