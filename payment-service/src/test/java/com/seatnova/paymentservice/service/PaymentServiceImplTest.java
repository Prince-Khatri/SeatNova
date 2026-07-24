package com.seatnova.paymentservice.service;

import com.fasterxml.jackson.databind.ObjectMapper;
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
