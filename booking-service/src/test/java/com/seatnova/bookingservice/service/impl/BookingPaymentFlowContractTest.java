package com.seatnova.bookingservice.service.impl;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.seatnova.bookingservice.config.RabbitMQConfig;
import com.seatnova.bookingservice.dto.BookingRequest;
import com.seatnova.bookingservice.dto.BookingResponse;
import com.seatnova.bookingservice.dto.ShowAvailability;
import com.seatnova.bookingservice.entity.Booking;
import com.seatnova.bookingservice.entity.BookingStatus;
import com.seatnova.bookingservice.entity.PaymentStatus;
import com.seatnova.bookingservice.repository.BookingRepository;
import com.seatnova.bookingservice.repository.ProcessedEventRepository;
import com.seatnova.bookingservice.service.BookingEventPublisher;
import com.seatnova.bookingservice.service.SeatLockService;
import com.seatnova.bookingservice.service.UserValidationService;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingPaymentFlowContractTest {

    @Test
    void theatreAvailabilityThroughMockPaymentEventConfirmsTheBooking() throws Exception {
        UUID showId = UUID.randomUUID();
        UUID screenId = UUID.randomUUID();
        UUID movieId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();

        JsonNode theatreResponse = new ObjectMapper().readTree("""
                {
                  "show": {
                    "id": "%s",
                    "movieId": "%s",
                    "startTime": "%s",
                    "endTime": "%s",
                    "language": "English",
                    "status": "ACTIVE",
                    "basePrice": 250.00
                  },
                  "screen": {"id": "%s", "name": "Screen 1", "totalSeats": 1},
                  "theatre": {
                    "id": "%s",
                    "name": "Contract Cinema",
                    "city": "Mumbai",
                    "address": "Test Road"
                  },
                  "seats": [{
                    "id": "%s",
                    "rowLabel": "A",
                    "seatNumber": 1,
                    "seatType": "REGULAR",
                    "status": "AVAILABLE",
                    "price": 250.00
                  }]
                }
                """.formatted(
                showId,
                movieId,
                LocalDateTime.now().plusHours(2),
                LocalDateTime.now().plusHours(5),
                screenId,
                UUID.randomUUID(),
                seatId));
        TheatreValidationServiceImpl theatreContract =
                new TheatreValidationServiceImpl(WebClient.builder());
        ShowAvailability availability = theatreContract.parseAvailability(theatreResponse, showId);

        BookingRepository bookings = mock(BookingRepository.class);
        SeatLockService seatLocks = mock(SeatLockService.class);
        UserValidationService users = mock(UserValidationService.class);
        BookingEventPublisher bookingEvents = mock(BookingEventPublisher.class);
        AtomicReference<Booking> storedBooking = new AtomicReference<>();
        when(users.validateUserId(userId)).thenReturn(true);
        when(bookings.saveAndFlush(any(Booking.class))).thenAnswer(invocation -> {
            Booking booking = invocation.getArgument(0);
            booking.setId(bookingId);
            storedBooking.set(booking);
            return booking;
        });
        when(bookings.findByIdForUpdate(bookingId))
                .thenAnswer(ignored -> Optional.of(storedBooking.get()));
        when(seatLocks.lockSeats(any(), anyList(), any(), any())).thenReturn(true);
        when(seatLocks.confirmSeats(showId, List.of(seatId), bookingId)).thenReturn(true);

        BookingServiceImpl bookingService = new BookingServiceImpl(
                bookings,
                seatLocks,
                users,
                ignored -> availability,
                bookingEvents);
        BookingRequest request = new BookingRequest();
        request.setUserId(userId);
        request.setShowId(showId);
        request.setSeatIds(List.of(seatId));
        request.setTotalAmount(new BigDecimal("250.00"));

        BookingResponse held = bookingService.reserveSeats(request);
        assertThat(held.getBookingStatus()).isEqualTo(BookingStatus.HOLD);
        verify(bookingEvents).sendPaymentEvent(
                org.mockito.ArgumentMatchers.eq(bookingId),
                org.mockito.ArgumentMatchers.eq(userId),
                org.mockito.ArgumentMatchers.argThat(amount ->
                        amount.compareTo(new BigDecimal("250.00")) == 0));

        ProcessedEventRepository processedEvents = mock(ProcessedEventRepository.class);
        PaymentEventConsumer paymentEvents = new PaymentEventConsumer(
                bookingService,
                new ProcessedEventService(processedEvents));
        paymentEvents.processPaymentSuccess(Map.of(
                "eventId", UUID.randomUUID().toString(),
                "eventType", RabbitMQConfig.PAYMENT_SUCCEEDED_KEY,
                "occurredAt", Instant.now().toString(),
                "bookingId", bookingId.toString(),
                "data", Map.of("paymentId", UUID.randomUUID().toString())));

        assertThat(storedBooking.get().getBookingStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(storedBooking.get().getPaymentStatus()).isEqualTo(PaymentStatus.SUCCESSFUL);
        verify(seatLocks).confirmSeats(showId, List.of(seatId), bookingId);
        verify(processedEvents).saveAndFlush(any());
    }
}
