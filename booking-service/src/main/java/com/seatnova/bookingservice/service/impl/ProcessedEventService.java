package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.entity.ProcessedEvent;
import com.seatnova.bookingservice.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class ProcessedEventService {
    private final ProcessedEventRepository processedEventRepository;

    @Transactional
    public void process(
            Map<String, Object> event,
            String expectedType,
            Consumer<java.util.UUID> handler) {
        EventEnvelope.ParsedEvent parsed = EventEnvelope.parse(event, expectedType);
        boolean alreadyProcessed = processedEventRepository.existsById(parsed.eventId());
        // #region agent log
        agentLog("initial", "H3", "ProcessedEventService.java:27", "payment event parsed",
                "\"eventId\":\"" + parsed.eventId() + "\",\"eventType\":\"" + parsed.eventType()
                        + "\",\"bookingId\":\"" + parsed.bookingId() + "\",\"alreadyProcessed\":"
                        + alreadyProcessed);
        // #endregion
        if (alreadyProcessed) {
            return;
        }

        handler.accept(parsed.bookingId());
        // #region agent log
        agentLog("initial", "H5", "ProcessedEventService.java:39", "payment event handler completed",
                "\"eventId\":\"" + parsed.eventId() + "\",\"bookingId\":\"" + parsed.bookingId() + "\"");
        // #endregion

        // A concurrent delivery may have completed while the booking row was locked.
        boolean eventRecordPersisted = false;
        String persistenceFailure = null;
        try {
            if (!processedEventRepository.existsById(parsed.eventId())) {
                processedEventRepository.saveAndFlush(
                        new ProcessedEvent(parsed.eventId(), parsed.eventType())
                );
            }
            eventRecordPersisted = true;
        } catch (RuntimeException exception) {
            persistenceFailure = exception.getClass().getSimpleName() + ": " + exception.getMessage();
            throw exception;
        } finally {
            // #region agent log
            agentLog("initial", "H6", "ProcessedEventService.java:58", "processed event persistence completed",
                    "\"eventId\":\"" + parsed.eventId() + "\",\"persisted\":" + eventRecordPersisted
                            + ",\"failure\":" + (persistenceFailure == null
                            ? "null"
                            : "\"" + persistenceFailure.replace("\\", "\\\\").replace("\"", "\\\"") + "\""));
            // #endregion
        }
    }

    private static void agentLog(String runId, String hypothesisId, String location, String message, String data) {
        try {
            Files.writeString(
                    Path.of("/Users/prince-khatri/Documents/Learning/seatnova/.cursor/debug-e8e1e2.log"),
                    "{\"sessionId\":\"e8e1e2\",\"runId\":\"" + runId + "\",\"hypothesisId\":\""
                            + hypothesisId + "\",\"location\":\"" + location + "\",\"message\":\""
                            + message + "\",\"data\":{" + data + "},\"timestamp\":"
                            + System.currentTimeMillis() + "}\n",
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (Exception ignored) {
            // Debug instrumentation must never affect event idempotency.
        }
    }
}
