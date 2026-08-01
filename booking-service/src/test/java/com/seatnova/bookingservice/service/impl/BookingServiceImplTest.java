package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.dto.BookingRequest;
import com.seatnova.bookingservice.dto.BookingResponse;
import com.seatnova.bookingservice.dto.ShowAvailability;
import com.seatnova.bookingservice.entity.Booking;
import com.seatnova.bookingservice.entity.BookingSeat;
import com.seatnova.bookingservice.entity.BookingStatus;
import com.seatnova.bookingservice.entity.PaymentStatus;
import com.seatnova.bookingservice.repository.BookingRepository;
import com.seatnova.bookingservice.service.BookingEventPublisher;
import com.seatnova.bookingservice.service.SeatLockService;
import com.seatnova.bookingservice.service.TheatreValidationService;
import com.seatnova.bookingservice.service.UserValidationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BookingServiceImplTest {

    private final BookingRepository bookingRepository = mock(BookingRepository.class);
    private final SeatLockService seatLockService = mock(SeatLockService.class);
    private final UserValidationService userValidationService = mock(UserValidationService.class);
    private final TheatreValidationService theatreValidationService = mock(TheatreValidationService.class);
    private final BookingEventPublisher eventPublisher = mock(BookingEventPublisher.class);

    private BookingServiceImpl service;

    @BeforeEach
    void setUp() {
        reset(bookingRepository, seatLockService, userValidationService, theatreValidationService, eventPublisher);
        service = new BookingServiceImpl(
                bookingRepository,
                seatLockService,
                userValidationService,
                theatreValidationService,
                eventPublisher
        );
    }

    @Test
    void latePaymentSuccessRequestsRefundAndDoesNotReclaimSeats() {
        Booking booking = booking(BookingStatus.EXPIRED, PaymentStatus.ABORTED);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.confirmBooking(booking.getId());
        service.confirmBooking(booking.getId());

        assertEquals(BookingStatus.CANCELLATION_PENDING, booking.getBookingStatus());
        assertEquals(PaymentStatus.REFUND_PENDING, booking.getPaymentStatus());
        verify(seatLockService, times(1))
                .releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
        verify(eventPublisher, times(1)).sendPaymentCancelEvent(
                booking.getId(), booking.getUserId(), booking.getTotalAmount()
        );
    }

    @Test
    void confirmedCancellationKeepsSeatsUntilRefundCompletes() {
        Booking booking = booking(BookingStatus.CONFIRMED, PaymentStatus.SUCCESSFUL);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.cancelBooking(booking.getId());

        assertEquals(BookingStatus.CANCELLATION_PENDING, booking.getBookingStatus());
        assertEquals(PaymentStatus.REFUND_PENDING, booking.getPaymentStatus());
        verifyNoInteractions(seatLockService);
        verify(eventPublisher).sendPaymentCancelEvent(
                booking.getId(), booking.getUserId(), booking.getTotalAmount()
        );
    }

    @Test
    void refundCompletionReleasesOwnedSeatsOnce() {
        Booking booking = booking(BookingStatus.CANCELLATION_PENDING, PaymentStatus.REFUND_PENDING);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(seatLockService.releaseSeats(any(), anyList(), any())).thenReturn(true);

        service.completeRefund(booking.getId());
        service.completeRefund(booking.getId());

        assertEquals(BookingStatus.CANCELLED, booking.getBookingStatus());
        assertEquals(PaymentStatus.REFUNDED, booking.getPaymentStatus());
        verify(seatLockService, times(1))
                .releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
    }

    @Test
    void refundFailureRetainsConfirmedSeats() {
        Booking booking = booking(BookingStatus.CANCELLATION_PENDING, PaymentStatus.REFUND_PENDING);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.failRefund(booking.getId());

        assertEquals(BookingStatus.REFUND_FAILED, booking.getBookingStatus());
        assertEquals(PaymentStatus.REFUND_FAILED, booking.getPaymentStatus());
        verifyNoInteractions(seatLockService);
    }

    @Test
    void paymentFailureReleasesHeldSeats() {
        Booking booking = booking(BookingStatus.HOLD, PaymentStatus.PENDING);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.releaseBooking(booking.getId());

        assertEquals(BookingStatus.EXPIRED, booking.getBookingStatus());
        assertEquals(PaymentStatus.FAILED, booking.getPaymentStatus());
        verify(seatLockService).releaseSeats(
                booking.getShowId(), seatIds(booking), booking.getId()
        );
    }

    @Test
    void cancellationBeforePaymentReleasesHeldSeats() {
        Booking booking = booking(BookingStatus.HOLD, PaymentStatus.PENDING);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.cancelBooking(booking.getId());

        assertEquals(BookingStatus.CANCELLED, booking.getBookingStatus());
        assertEquals(PaymentStatus.ABORTED, booking.getPaymentStatus());
        verify(seatLockService).releaseSeats(
                booking.getShowId(), seatIds(booking), booking.getId()
        );
    }

    @Test
    void expiredPaymentWindowReleasesHeldSeats() {
        Booking booking = booking(BookingStatus.HOLD, PaymentStatus.PENDING);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.expireBooking(booking.getId());

        assertEquals(BookingStatus.EXPIRED, booking.getBookingStatus());
        assertEquals(PaymentStatus.ABORTED, booking.getPaymentStatus());
        verify(seatLockService).releaseSeats(
                booking.getShowId(), seatIds(booking), booking.getId()
        );
    }

    @Test
    void expiryDeliveryIsHarmlessAfterConfirmation() {
        Booking booking = booking(BookingStatus.CONFIRMED, PaymentStatus.SUCCESSFUL);
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));

        service.expireBooking(booking.getId());

        assertEquals(BookingStatus.CONFIRMED, booking.getBookingStatus());
        verifyNoInteractions(seatLockService, eventPublisher);
    }

    @Test
    void reserveUsesAuthoritativePriceAndPassesHoldTtl() {
        UUID seatOne = UUID.randomUUID();
        UUID seatTwo = UUID.randomUUID();
        BookingRequest request = request(List.of(seatOne, seatTwo), new BigDecimal("500.00"));
        ShowAvailability availability = availability(request, Set.of(seatOne, seatTwo), new BigDecimal("250.00"));
        when(userValidationService.validateUserId(request.getUserId())).thenReturn(true);
        when(theatreValidationService.getAvailability(request.getShowId())).thenReturn(availability);
        when(bookingRepository.saveAndFlush(any())).thenAnswer(invocation -> {
            Booking booking = invocation.getArgument(0);
            booking.setId(UUID.randomUUID());
            return booking;
        });
        when(seatLockService.lockSeats(eq(request.getShowId()), eq(request.getSeatIds()), any(), any()))
                .thenReturn(true);

        BookingResponse response = service.reserveSeats(request);

        assertEquals(new BigDecimal("500.00"), response.getTotalAmount());
        assertNotNull(response.getExpiresAt());
        verify(seatLockService).lockSeats(
                eq(request.getShowId()),
                eq(request.getSeatIds()),
                any(),
                eq(java.time.Duration.ofMinutes(10))
        );
    }

    @Test
    void reserveRejectsDuplicateSeatsBeforeCallingTheatre() {
        UUID seatId = UUID.randomUUID();
        BookingRequest request = request(List.of(seatId, seatId), new BigDecimal("500.00"));
        when(userValidationService.validateUserId(request.getUserId())).thenReturn(true);

        assertThrows(RuntimeException.class, () -> service.reserveSeats(request));

        verifyNoInteractions(theatreValidationService, bookingRepository, seatLockService);
    }

    @Test
    void reserveRejectsSubmittedAmountThatDoesNotMatchAuthoritativePrice() {
        UUID seatId = UUID.randomUUID();
        BookingRequest request = request(List.of(seatId), new BigDecimal("1.00"));
        when(userValidationService.validateUserId(request.getUserId())).thenReturn(true);
        when(theatreValidationService.getAvailability(request.getShowId()))
                .thenReturn(availability(request, Set.of(seatId), new BigDecimal("250.00")));

        assertThrows(RuntimeException.class, () -> service.reserveSeats(request));

        verifyNoInteractions(bookingRepository, seatLockService);
    }

    @Test
    void confirmSeatOwnershipFailureDeterministicallyRequestsRefund() {
        Booking booking = booking(BookingStatus.HOLD, PaymentStatus.PENDING);
        booking.setExpiresAt(LocalDateTime.now().plusMinutes(5));
        when(bookingRepository.findByIdForUpdate(booking.getId())).thenReturn(Optional.of(booking));
        when(seatLockService.confirmSeats(any(), anyList(), any())).thenReturn(false);

        service.confirmBooking(booking.getId());

        assertEquals(BookingStatus.CANCELLATION_PENDING, booking.getBookingStatus());
        assertEquals(PaymentStatus.REFUND_PENDING, booking.getPaymentStatus());
        verify(eventPublisher).sendPaymentCancelEvent(
                booking.getId(), booking.getUserId(), booking.getTotalAmount()
        );
    }

    private Booking booking(BookingStatus bookingStatus, PaymentStatus paymentStatus) {
        Booking booking = new Booking();
        booking.setId(UUID.randomUUID());
        booking.setUserId(UUID.randomUUID());
        booking.setShowId(UUID.randomUUID());
        booking.setTotalAmount(new BigDecimal("250.00"));
        booking.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        booking.setBookingStatus(bookingStatus);
        booking.setPaymentStatus(paymentStatus);

        BookingSeat seat = new BookingSeat();
        seat.setSeatId(UUID.randomUUID());
        seat.setBooking(booking);
        booking.setBookingSeats(List.of(seat));
        return booking;
    }

    private List<UUID> seatIds(Booking booking) {
        return booking.getBookingSeats().stream().map(BookingSeat::getSeatId).toList();
    }

    private BookingRequest request(List<UUID> seatIds, BigDecimal total) {
        BookingRequest request = new BookingRequest();
        request.setUserId(UUID.randomUUID());
        request.setShowId(UUID.randomUUID());
        request.setSeatIds(seatIds);
        request.setTotalAmount(total);
        return request;
    }

    private ShowAvailability availability(
            BookingRequest request,
            Set<UUID> seatIds,
            BigDecimal basePrice) {
        return new ShowAvailability(
                request.getShowId(),
                UUID.randomUUID(),
                LocalDateTime.now().plusHours(2),
                "ACTIVE",
                basePrice,
                seatIds
        );
    }
}
