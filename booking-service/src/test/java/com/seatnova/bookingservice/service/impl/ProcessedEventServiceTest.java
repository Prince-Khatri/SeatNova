package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.repository.ProcessedEventRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProcessedEventServiceTest {

    private final ProcessedEventRepository repository = mock(ProcessedEventRepository.class);
    private final ProcessedEventService service = new ProcessedEventService(repository);

    @Test
    void duplicateEventDoesNotInvokeHandler() {
        UUID eventId = UUID.randomUUID();
        when(repository.existsById(eventId)).thenReturn(true);
        @SuppressWarnings("unchecked")
        Consumer<UUID> handler = mock(Consumer.class);

        service.process(event(eventId), "payment.succeeded", handler);

        verifyNoInteractions(handler);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void newEventRunsHandlerAndStoresMarker() {
        UUID eventId = UUID.randomUUID();
        when(repository.existsById(eventId)).thenReturn(false);
        @SuppressWarnings("unchecked")
        Consumer<UUID> handler = mock(Consumer.class);

        service.process(event(eventId), "payment.succeeded", handler);

        verify(handler).accept(any(UUID.class));
        verify(repository).saveAndFlush(any());
    }

    private Map<String, Object> event(UUID eventId) {
        return Map.of(
                "eventId", eventId.toString(),
                "eventType", "payment.succeeded",
                "occurredAt", Instant.now().toString(),
                "bookingId", UUID.randomUUID().toString()
        );
    }
}
