package com.seatnova.paymentservice.event.consumer;

import com.seatnova.paymentservice.config.RabbitMQConfig;
import com.seatnova.paymentservice.dto.RefundRequest;
import com.seatnova.paymentservice.entity.ProcessedEvent;
import com.seatnova.paymentservice.repository.ProcessedEventRepository;
import com.seatnova.paymentservice.service.PaymentException;
import com.seatnova.paymentservice.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class BookingEventConsumer {

    private final PaymentService paymentService;
    private final ProcessedEventRepository processedEventRepository;

    @RabbitListener(queues = RabbitMQConfig.BOOKING_CREATED_QUEUE)
    public void bookingCreatedEvent(Map<String, Object> event) {
        processOnce(event, RabbitMQConfig.BOOKING_CREATED_KEY, () -> {
            Map<String, Object> values = eventData(event);
            paymentService.createOrderFromBooking(
                    requiredUuid(values, event, "bookingId"),
                    requiredUuid(values, event, "userId"),
                    requiredDecimal(values, event, "totalAmount"));
        });
    }

    @RabbitListener(queues = RabbitMQConfig.BOOKING_CANCELLED_QUEUE)
    public void bookingCancelled(Map<String, Object> event) {
        processOnce(event, RabbitMQConfig.BOOKING_CANCELLED_KEY, () -> {
            Map<String, Object> values = eventData(event);
            paymentService.refundPayment(new RefundRequest(
                    requiredUuid(values, event, "bookingId")));
        });
    }

    private void processOnce(
            Map<String, Object> event,
            String expectedType,
            Runnable work) {
        if (event == null) {
            throw new PaymentException("Booking event payload is required");
        }
        String eventType = optionalString(event.get("eventType"));
        if (eventType != null && !expectedType.equals(eventType)) {
            throw new PaymentException(
                    "Expected " + expectedType + " but received " + eventType);
        }

        String eventId = optionalString(event.get("eventId"));
        if (eventId != null && processedEventRepository.existsById(eventId)) {
            return;
        }

        work.run();

        // Persist only after successful domain work. Legacy producers without
        // eventId still rely on payment/refund status idempotency.
        if (eventId != null) {
            try {
                processedEventRepository.saveAndFlush(
                        new ProcessedEvent(eventId, expectedType));
            } catch (DataIntegrityViolationException concurrentDuplicate) {
                if (!processedEventRepository.existsById(eventId)) {
                    throw concurrentDuplicate;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> eventData(Map<String, Object> event) {
        Object data = event.get("data");
        return data instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : event;
    }

    private UUID requiredUuid(
            Map<String, Object> values,
            Map<String, Object> envelope,
            String field) {
        Object value = values.containsKey(field)
                ? values.get(field)
                : envelope.get(field);
        if (value instanceof UUID uuid) {
            return uuid;
        }
        String text = optionalString(value);
        try {
            return text == null ? fail(field) : UUID.fromString(text);
        } catch (IllegalArgumentException exception) {
            throw new PaymentException("Invalid UUID for booking event field: " + field);
        }
    }

    private BigDecimal requiredDecimal(
            Map<String, Object> values,
            Map<String, Object> envelope,
            String field) {
        Object value = values.containsKey(field)
                ? values.get(field)
                : envelope.get(field);
        try {
            BigDecimal decimal = value instanceof BigDecimal bigDecimal
                    ? bigDecimal
                    : value instanceof Number number
                    ? new BigDecimal(number.toString())
                    : new BigDecimal(optionalString(value));
            if (decimal.compareTo(BigDecimal.ZERO) <= 0) {
                throw new NumberFormatException();
            }
            return decimal;
        } catch (NullPointerException | NumberFormatException exception) {
            throw new PaymentException(
                    "Invalid decimal for booking event field: " + field);
        }
    }

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private UUID fail(String field) {
        throw new PaymentException("Missing booking event field: " + field);
    }
}
