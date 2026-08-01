package com.seatnova.bookingservice.service.impl;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

final class EventEnvelope {

    private EventEnvelope() {
    }

    static Map<String, Object> create(String eventType, UUID bookingId) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("eventType", eventType);
        event.put("occurredAt", Instant.now().toString());
        event.put("bookingId", bookingId.toString());
        return event;
    }

    static ParsedEvent parse(Map<String, Object> event, String expectedType) {
        if (event == null) {
            throw malformed("Event payload is required", null);
        }

        String eventId = requiredString(event, "eventId");
        String eventType = requiredString(event, "eventType");
        String occurredAt = requiredString(event, "occurredAt");
        String bookingId = requiredString(event, "bookingId");

        if (!expectedType.equals(eventType)) {
            throw malformed("Expected eventType " + expectedType + " but received " + eventType, null);
        }

        try {
            UUID parsedEventId = UUID.fromString(eventId);
            Instant.parse(occurredAt);
            return new ParsedEvent(parsedEventId, eventType, UUID.fromString(bookingId));
        } catch (IllegalArgumentException | DateTimeParseException exception) {
            throw malformed("Invalid UUID or occurredAt in event envelope", exception);
        }
    }

    private static String requiredString(Map<String, Object> event, String field) {
        Object value = event.get(field);
        if (!(value instanceof String stringValue) || stringValue.isBlank()) {
            throw malformed("Event field '" + field + "' must be a non-empty string", null);
        }
        return stringValue;
    }

    private static AmqpRejectAndDontRequeueException malformed(String message, Throwable cause) {
        return new AmqpRejectAndDontRequeueException(message, cause);
    }

    record ParsedEvent(UUID eventId, String eventType, UUID bookingId) {
    }
}
