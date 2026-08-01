package com.seatnova.paymentservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seatnova.paymentservice.dto.CreateOrderRequest;
import com.seatnova.paymentservice.dto.CreateOrderResponse;
import com.seatnova.paymentservice.dto.RefundRequest;
import com.seatnova.paymentservice.entity.BookingPaymentStatus;
import com.seatnova.paymentservice.entity.Payment;
import com.seatnova.paymentservice.entity.PaymentMethod;
import com.seatnova.paymentservice.event.publisher.PaymentEventPublisher;
import com.seatnova.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class PaymentServiceImplTest {

    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final PaymentEventPublisher eventPublisher = mock(PaymentEventPublisher.class);
    private final ObjectProvider<RazorpayService> razorpayServiceProvider = mock(ObjectProvider.class);

    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PaymentServiceImpl(
                paymentRepository,
                eventPublisher,
                new ObjectMapper(),
                razorpayServiceProvider);
        ReflectionTestUtils.setField(service, "mockEnabled", true);
    }

    @Test
    void mockBookingCreationSucceedsWithoutGatewayConfiguration() {
        UUID bookingId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(paymentRepository.findByBookingId(bookingId))
                .thenReturn(Optional.empty());
        when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CreateOrderResponse response = service.createOrderFromBooking(
                bookingId,
                userId,
                new BigDecimal("499.50"));

        assertEquals("INR", response.getCurrency());
        assertTrue(response.getRazorpayOrderId().startsWith("order_mock_"));
        assertTrue(response.getMessage().contains("already successful"));
        verify(razorpayServiceProvider, never()).getIfAvailable();
        verify(eventPublisher).publishPaymentSucceeded(eq(bookingId), anyMap());
    }

    @Test
    void orderLookupBeforeBookingEventReturnsNotFound() {
        UUID bookingId = UUID.randomUUID();
        when(paymentRepository.findByBookingId(bookingId))
                .thenReturn(Optional.empty());

        PaymentNotFoundException exception = assertThrows(
                PaymentNotFoundException.class,
                () -> service.createOrder(new CreateOrderRequest(bookingId)));

        assertTrue(exception.getMessage().contains("booking.created"));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void mockWebhookIsAcknowledgedWithoutPayloadSignatureOrGateway() {
        service.handleWebhook("not-json", null);

        verify(razorpayServiceProvider, never()).getIfAvailable();
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void duplicateBookingCreatedReusesPaymentAndRepublishesTerminalResult() {
        Payment payment = successfulPayment();
        when(paymentRepository.findByBookingId(payment.getBookingId()))
                .thenReturn(Optional.of(payment));

        service.createOrderFromBooking(
                payment.getBookingId(),
                payment.getUserId(),
                payment.getAmount());

        verify(paymentRepository, never()).saveAndFlush(payment);
        verify(eventPublisher).publishPaymentSucceeded(
                eq(payment.getBookingId()),
                anyMap());
    }

    @Test
    void refundRejectsEveryNonSuccessfulNonRefundedState() {
        for (BookingPaymentStatus status : new BookingPaymentStatus[] {
                BookingPaymentStatus.CREATED,
                BookingPaymentStatus.PENDING,
                BookingPaymentStatus.FAILED
        }) {
            Payment payment = successfulPayment();
            payment.setStatus(status);
            when(paymentRepository.findByBookingIdForUpdate(payment.getBookingId()))
                    .thenReturn(Optional.of(payment));

            InvalidPaymentException exception = assertThrows(
                    InvalidPaymentException.class,
                    () -> service.refundPayment(
                            new RefundRequest(payment.getBookingId())));

            assertEquals("Only SUCCESS payments can be refunded", exception.getMessage());
        }

        verify(razorpayServiceProvider, never()).getIfAvailable();
        verify(paymentRepository, never()).save(any());
        verify(eventPublisher, never()).publishRefundCompleted(any(), anyMap());
    }

    @Test
    void successfulMockPaymentCanBeRefundedWithoutGateway() {
        Payment payment = successfulPayment();
        when(paymentRepository.findByBookingIdForUpdate(payment.getBookingId()))
                .thenReturn(Optional.of(payment));

        service.refundPayment(new RefundRequest(payment.getBookingId()));

        assertEquals(BookingPaymentStatus.REFUNDED, payment.getStatus());
        verify(paymentRepository).save(payment);
        verify(razorpayServiceProvider, never()).getIfAvailable();
        verify(eventPublisher).publishRefundCompleted(
                eq(payment.getBookingId()),
                anyMap());
    }

    @Test
    void duplicateRefundRepublishesCompletionWithoutCallingGateway() {
        Payment payment = successfulPayment();
        payment.setStatus(BookingPaymentStatus.REFUNDED);
        when(paymentRepository.findByBookingIdForUpdate(payment.getBookingId()))
                .thenReturn(Optional.of(payment));

        service.refundPayment(new RefundRequest(payment.getBookingId()));

        verify(razorpayServiceProvider, never()).getIfAvailable();
        verify(eventPublisher).publishRefundCompleted(
                eq(payment.getBookingId()),
                anyMap());
    }

    @Test
    void duplicateSuccessWebhookDoesNotSaveOrRepublish() {
        Payment payment = successfulPayment();
        when(paymentRepository.findByRazorpayOrderIdForUpdate(
                payment.getRazorpayOrderId()))
                .thenReturn(Optional.of(payment));

        service.markPaymentSuccess(
                payment.getRazorpayOrderId(),
                payment.getRazorpayPaymentId(),
                "upi");

        verify(paymentRepository, never()).save(any());
        verify(eventPublisher, never()).publishPaymentSucceeded(any(), anyMap());
    }

    @Test
    void duplicateFailureAndLateCaptureDoNotReverseTerminalStates() {
        Payment failed = successfulPayment();
        failed.setStatus(BookingPaymentStatus.FAILED);
        when(paymentRepository.findByRazorpayOrderIdForUpdate(
                failed.getRazorpayOrderId()))
                .thenReturn(Optional.of(failed));

        service.markPaymentFailed(failed.getRazorpayOrderId(), "declined");
        service.markPaymentSuccess(
                failed.getRazorpayOrderId(),
                "late_payment_id",
                "card");

        assertEquals(BookingPaymentStatus.FAILED, failed.getStatus());
        assertNotNull(failed.getRazorpayPaymentId());
        verify(paymentRepository, never()).save(any());
        verify(eventPublisher, never()).publishPaymentFailed(any(), any(), anyMap());
        verify(eventPublisher, never()).publishPaymentSucceeded(any(), anyMap());
    }

    private Payment successfulPayment() {
        return Payment.builder()
                .id(UUID.randomUUID())
                .bookingId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .razorpayOrderId("order_test")
                .razorpayPaymentId("payment_test")
                .amount(new BigDecimal("499.50"))
                .currency("INR")
                .status(BookingPaymentStatus.SUCCESS)
                .method(PaymentMethod.UPI)
                .build();
    }
}
