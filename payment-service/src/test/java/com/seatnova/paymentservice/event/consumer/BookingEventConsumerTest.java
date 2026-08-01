package com.seatnova.paymentservice.event.consumer;

import com.seatnova.paymentservice.entity.ProcessedEvent;
import com.seatnova.paymentservice.repository.ProcessedEventRepository;
import com.seatnova.paymentservice.service.PaymentException;
import com.seatnova.paymentservice.service.PaymentService;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingEventConsumerTest {

    private final PaymentService paymentService = mock(PaymentService.class);
    private final ProcessedEventRepository processedEvents =
            mock(ProcessedEventRepository.class);
    private final BookingEventConsumer consumer =
            new BookingEventConsumer(paymentService, processedEvents);

    @Test
    void parsesStringEnvelopeAndMarksEventAfterSuccess() {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Map<String, Object> event = Map.of(
                "eventId", "event-1",
                "eventType", "booking.created",
                "bookingId", bookingId.toString(),
                "data", Map.of(
                        "userId", userId.toString(),
                        "totalAmount", "499.50"));

        consumer.bookingCreatedEvent(event);

        verify(paymentService).createOrderFromBooking(
                bookingId, userId, new BigDecimal("499.50"));
        verify(processedEvents).saveAndFlush(any(ProcessedEvent.class));
    }

    @Test
    void ignoresPreviouslyProcessedEventWithoutRepeatingDomainWork() {
        Map<String, Object> event = Map.of(
                "eventId", "event-duplicate",
                "eventType", "booking.created");
        when(processedEvents.existsById("event-duplicate")).thenReturn(true);

        consumer.bookingCreatedEvent(event);

        verify(paymentService, never()).createOrderFromBooking(any(), any(), any());
        verify(processedEvents, never()).saveAndFlush(any());
    }

    @Test
    void doesNotMarkFailedWorkAsProcessed() {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Map<String, Object> event = Map.of(
                "eventId", "event-2",
                "bookingId", bookingId,
                "userId", userId,
                "totalAmount", 100);
        when(paymentService.createOrderFromBooking(
                bookingId, userId, new BigDecimal("100")))
                .thenThrow(new PaymentException("gateway unavailable"));

        assertThrows(
                PaymentException.class,
                () -> consumer.bookingCreatedEvent(event));

        verify(processedEvents, never()).saveAndFlush(any());
    }

    @Test
    void rejectsMalformedIdentifiers() {
        Map<String, Object> event = Map.of(
                "bookingId", "not-a-uuid",
                "userId", UUID.randomUUID(),
                "totalAmount", "100");

        assertThrows(
                PaymentException.class,
                () -> consumer.bookingCreatedEvent(event));

        verify(paymentService, never()).createOrderFromBooking(any(), any(), any());
    }
}
