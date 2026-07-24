package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.config.RabbitMQConfig;
import com.seatnova.bookingservice.service.BookingEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class BookingEventPublisherImpl implements BookingEventPublisher {
    private final RabbitTemplate rabbitTemplate;

    @Override
    public void sendPaymentEvent(UUID bookingId, UUID userId, BigDecimal totalAmount) {
        Map<String, Object> event = EventEnvelope.create(RabbitMQConfig.BOOKING_CREATED_KEY, bookingId);
        event.put("userId", userId.toString());
        event.put("totalAmount", totalAmount.toPlainString());
        publishAfterCommit(RabbitMQConfig.BOOKING_EXCHANGE, RabbitMQConfig.BOOKING_CREATED_KEY, event, null);
    }

    @Override
    public void sendPaymentCancelEvent(UUID bookingId, UUID userId, BigDecimal totalAmount) {
        Map<String, Object> event = EventEnvelope.create(RabbitMQConfig.BOOKING_CANCELLED_KEY, bookingId);
        event.put("userId", userId.toString());
        event.put("totalAmount", totalAmount.toPlainString());
        publishAfterCommit(RabbitMQConfig.BOOKING_EXCHANGE, RabbitMQConfig.BOOKING_CANCELLED_KEY, event, null);
    }

    @Override
    public void sendBookingExpiryEvent(UUID bookingId, Duration delay) {
        Map<String, Object> event = EventEnvelope.create(RabbitMQConfig.BOOKING_EXPIRY_KEY, bookingId);
        publishAfterCommit(
                RabbitMQConfig.BOOKING_DELAY_EXCHANGE,
                RabbitMQConfig.BOOKING_DELAY_KEY,
                event,
                delay
        );
    }

    private void publishAfterCommit(
            String exchange,
            String routingKey,
            Map<String, Object> event,
            Duration expiration) {
        Runnable publish = () -> publishConfirmed(exchange, routingKey, event, expiration);
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            publish.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish.run();
            }
        });
    }

    private void publishConfirmed(
            String exchange,
            String routingKey,
            Map<String, Object> event,
            Duration expiration) {
        CorrelationData correlation = new CorrelationData((String) event.get("eventId"));
        rabbitTemplate.convertAndSend(exchange, routingKey, event, message -> {
            if (expiration != null) {
                message.getMessageProperties().setExpiration(Long.toString(expiration.toMillis()));
            }
            return message;
        }, correlation);

        try {
            CorrelationData.Confirm confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
            if (!confirm.ack()) {
                throw new AmqpException("Broker rejected event " + correlation.getId() + ": " + confirm.reason());
            }
            if (correlation.getReturned() != null) {
                throw new AmqpException(
                        "Event " + correlation.getId() + " was unroutable: "
                                + correlation.getReturned().getReplyText()
                );
            }
        } catch (AmqpException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new AmqpException("Publisher confirm failed for event " + correlation.getId(), exception);
        }
    }
}
