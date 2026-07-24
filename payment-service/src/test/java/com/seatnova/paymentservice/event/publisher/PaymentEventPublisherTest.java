package com.seatnova.paymentservice.event.publisher;

import com.seatnova.paymentservice.config.RabbitMQConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class PaymentEventPublisherTest {

    @Test
    @SuppressWarnings("unchecked")
    void publishesTheSharedMapEnvelope() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.PAYMENT_EXCHANGE),
                eq(RabbitMQConfig.REFUND_COMPLETED_KEY),
                any(Object.class),
                any(CorrelationData.class));
        PaymentEventPublisher publisher = new PaymentEventPublisher(rabbitTemplate);
        UUID bookingId = UUID.randomUUID();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paymentId", UUID.randomUUID());

        publisher.publishRefundCompleted(bookingId, data);

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(
                eq(RabbitMQConfig.PAYMENT_EXCHANGE),
                eq(RabbitMQConfig.REFUND_COMPLETED_KEY),
                eventCaptor.capture(),
                any(CorrelationData.class));
        Map<String, Object> event = (Map<String, Object>) eventCaptor.getValue();
        assertNotNull(event.get("eventId"));
        assertNotNull(event.get("occurredAt"));
        assertEquals("refund.completed", event.get("eventType"));
        assertEquals(bookingId.toString(), event.get("bookingId"));
        Map<String, Object> normalizedData = (Map<String, Object>) event.get("data");
        assertEquals(data.get("paymentId").toString(), normalizedData.get("paymentId"));
    }
}
