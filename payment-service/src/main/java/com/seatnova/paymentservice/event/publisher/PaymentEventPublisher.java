package com.seatnova.paymentservice.event.publisher;

import com.seatnova.paymentservice.config.RabbitMQConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publishPaymentSucceeded(UUID bookingId, Map<String, Object> data) {
        publish(RabbitMQConfig.PAYMENT_SUCCEEDED_KEY, bookingId, data);
    }

    public void publishPaymentFailed(
            UUID bookingId,
            String reason,
            Map<String, Object> data) {
        data.put("reason", reason == null ? "Payment failed" : reason);
        publish(RabbitMQConfig.PAYMENT_FAILED_KEY, bookingId, data);
    }

    public void publishRefundCompleted(UUID bookingId, Map<String, Object> data) {
        publish(RabbitMQConfig.REFUND_COMPLETED_KEY, bookingId, data);
    }

    public void publishRefundFailed(
            UUID bookingId,
            String reason,
            Map<String, Object> data) {
        data.put("reason", reason == null ? "Refund failed" : reason);
        publish(RabbitMQConfig.REFUND_FAILED_KEY, bookingId, data);
    }

    private void publish(
            String eventType,
            UUID bookingId,
            Map<String, Object> data) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", UUID.randomUUID().toString());
        event.put("eventType", eventType);
        event.put("occurredAt", Instant.now().toString());
        event.put("bookingId", bookingId.toString());
        event.put("data", normalize(data));

        Runnable send = () -> publishConfirmed(eventType, event);
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            send.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                send.run();
            }
        });
    }

    private void publishConfirmed(String eventType, Map<String, Object> event) {
        CorrelationData correlation = new CorrelationData((String) event.get("eventId"));
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.PAYMENT_EXCHANGE,
                eventType,
                event,
                correlation);
        try {
            CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.ack()) {
                throw new AmqpException(
                        "Broker rejected event " + correlation.getId() + ": " + confirm.reason());
            }
            if (correlation.getReturned() != null) {
                throw new AmqpException(
                        "Event " + correlation.getId() + " was unroutable: "
                                + correlation.getReturned().getReplyText());
            }
        } catch (AmqpException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AmqpException(
                    "Publisher confirm failed for event " + correlation.getId(),
                    exception);
        }
    }

    private Map<String, Object> normalize(Map<String, Object> data) {
        Map<String, Object> normalized = new LinkedHashMap<>();
        data.forEach((key, value) -> normalized.put(key, normalizeValue(value)));
        return normalized;
    }

    private Object normalizeValue(Object value) {
        if (value instanceof UUID
                || value instanceof Instant
                || value instanceof BigDecimal
                || value instanceof Enum<?>) {
            return value.toString();
        }
        return value;
    }
}
