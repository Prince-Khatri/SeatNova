package com.seatnova.paymentservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seatnova.paymentservice.dto.CreateOrderRequest;
import com.seatnova.paymentservice.dto.CreateOrderResponse;
import com.seatnova.paymentservice.dto.PaymentResponse;
import com.seatnova.paymentservice.dto.RefundRequest;
import com.seatnova.paymentservice.dto.RefundResponse;
import com.seatnova.paymentservice.entity.BookingPaymentStatus;
import com.seatnova.paymentservice.entity.Payment;
import com.seatnova.paymentservice.entity.PaymentMethod;
import com.seatnova.paymentservice.event.publisher.PaymentEventPublisher;
import com.seatnova.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Primary
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final PaymentEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<RazorpayService> razorpayServiceProvider;

    @Value("${payment.gateway.mock-enabled:true}")
    private boolean mockEnabled;

    /**
     * Backs the legacy POST /payments/order route as a lookup/continuation
     * operation. Payment initialization happens only from booking.created.
     */
    @Override
    @Transactional(readOnly = true)
    public CreateOrderResponse createOrder(CreateOrderRequest request) {
        UUID bookingId = requireBookingId(request == null ? null : request.getBookingId());
        return paymentRepository.findByBookingId(bookingId)
                .map(this::mapCreateOrderResponse)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment order is not initialized for booking "
                                + bookingId
                                + "; wait for booking.created before continuing"));
    }

    @Override
    public CreateOrderResponse createOrderFromBooking(
            UUID bookingId,
            UUID userId,
            BigDecimal amount) {
        requireBookingId(bookingId);
        if (userId == null) {
            throw new PaymentException("Booking user ID is required");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaymentException("Booking amount must be greater than zero");
        }

        Payment existing = paymentRepository.findByBookingId(bookingId).orElse(null);
        if (existing != null) {
            validateBookingFacts(existing, userId, amount);
            republishTerminalPayment(existing);
            return mapCreateOrderResponse(existing);
        }

        Payment payment;
        try {
            payment = mockEnabled
                    ? createMockPayment(bookingId, userId, amount)
                    : createRazorpayPayment(bookingId, userId, amount);
            payment = paymentRepository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException race) {
            Payment winner = paymentRepository.findByBookingId(bookingId)
                    .orElseThrow(() -> race);
            validateBookingFacts(winner, userId, amount);
            return mapCreateOrderResponse(winner);
        } catch (RuntimeException failure) {
            eventPublisher.publishPaymentFailed(
                    bookingId,
                    failure.getMessage(),
                    failureData(null, userId, null));
            throw failure;
        }

        if (payment.getStatus() == BookingPaymentStatus.SUCCESS) {
            eventPublisher.publishPaymentSucceeded(
                    payment.getBookingId(),
                    successData(payment));
        }
        return mapCreateOrderResponse(payment);
    }

    private Payment createMockPayment(UUID bookingId, UUID userId, BigDecimal amount) {
        return Payment.builder()
                .bookingId(bookingId)
                .userId(userId)
                .razorpayOrderId("order_mock_" + UUID.randomUUID())
                .razorpayPaymentId("pay_mock_" + UUID.randomUUID())
                .amount(amount)
                .currency("INR")
                .status(BookingPaymentStatus.SUCCESS)
                .method(PaymentMethod.UPI)
                .build();
    }

    private Payment createRazorpayPayment(UUID bookingId, UUID userId, BigDecimal amount) {
        com.razorpay.Order order = getRazorpayService().createOrder(amount);
        return Payment.builder()
                .bookingId(bookingId)
                .userId(userId)
                .razorpayOrderId(order.get("id"))
                .amount(amount)
                .currency("INR")
                .status(BookingPaymentStatus.CREATED)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getPayment(UUID bookingId) {
        Payment payment = paymentRepository.findByBookingId(requireBookingId(bookingId))
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for booking: " + bookingId));
        return mapPaymentResponse(payment);
    }

    @Override
    @Transactional
    public RefundResponse refundPayment(RefundRequest request) {
        UUID bookingId = requireBookingId(request == null ? null : request.getBookingId());
        Payment payment = paymentRepository.findByBookingIdForUpdate(bookingId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for booking: " + bookingId));

        if (payment.getStatus() == BookingPaymentStatus.REFUNDED) {
            eventPublisher.publishRefundCompleted(payment.getBookingId(), refundData(payment));
            return mapRefundResponse(payment);
        }
        if (payment.getStatus() != BookingPaymentStatus.SUCCESS) {
            throw new InvalidPaymentException("Only SUCCESS payments can be refunded");
        }

        try {
            if (!mockEnabled) {
                getRazorpayService().refund(payment.getRazorpayPaymentId());
            }
            payment.setStatus(BookingPaymentStatus.REFUNDED);
            paymentRepository.save(payment);
            eventPublisher.publishRefundCompleted(payment.getBookingId(), refundData(payment));
            return mapRefundResponse(payment);
        } catch (RuntimeException failure) {
            eventPublisher.publishRefundFailed(
                    payment.getBookingId(),
                    failure.getMessage(),
                    refundData(payment));
            throw failure;
        }
    }

    @Override
    @Transactional
    public void handleWebhook(String payload, String signature) {
        if (mockEnabled) {
            return;
        }
        if (signature == null || signature.isBlank()) {
            throw new PaymentException("Razorpay webhook signature is required");
        }
        RazorpayService razorpay = getRazorpayService();
        if (!razorpay.verifyWebhook(payload, signature)) {
            throw new PaymentException("Invalid Razorpay webhook signature");
        }

        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode entity = root.path("payload").path("payment").path("entity");
            String orderId = requiredText(entity, "order_id");
            switch (root.path("event").asText()) {
                case "payment.captured" -> markPaymentSuccess(
                        orderId,
                        requiredText(entity, "id"),
                        entity.path("method").asText(null));
                case "payment.failed" -> markPaymentFailed(
                        orderId,
                        entity.path("error_description").asText("Payment failed"));
                default -> {
                    // Razorpay sends many event types; unsupported types are acknowledged.
                }
            }
        } catch (PaymentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new PaymentException("Unable to process webhook", exception);
        }
    }

    @Override
    @Transactional
    public void markPaymentSuccess(
            String razorpayOrderId,
            String razorpayPaymentId,
            String method) {
        Payment payment = paymentRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for Razorpay order: " + razorpayOrderId));
        if (payment.getStatus() == BookingPaymentStatus.SUCCESS) {
            return;
        }
        if (payment.getStatus() == BookingPaymentStatus.REFUNDED
                || payment.getStatus() == BookingPaymentStatus.FAILED) {
            // A delayed or out-of-order capture must not reverse a terminal state.
            return;
        }
        payment.setRazorpayPaymentId(razorpayPaymentId);
        payment.setMethod(parsePaymentMethod(method));
        payment.setStatus(BookingPaymentStatus.SUCCESS);
        paymentRepository.save(payment);
        eventPublisher.publishPaymentSucceeded(payment.getBookingId(), successData(payment));
    }

    @Override
    @Transactional
    public void markPaymentFailed(String razorpayOrderId, String reason) {
        Payment payment = paymentRepository.findByRazorpayOrderIdForUpdate(razorpayOrderId)
                .orElseThrow(() -> new PaymentNotFoundException(
                        "Payment not found for Razorpay order: " + razorpayOrderId));
        if (payment.getStatus() == BookingPaymentStatus.FAILED) {
            return;
        }
        if (payment.getStatus() == BookingPaymentStatus.SUCCESS
                || payment.getStatus() == BookingPaymentStatus.REFUNDED) {
            return;
        }
        payment.setStatus(BookingPaymentStatus.FAILED);
        paymentRepository.save(payment);
        eventPublisher.publishPaymentFailed(
                payment.getBookingId(),
                reason,
                failureData(payment.getId(), payment.getUserId(), payment.getRazorpayOrderId()));
    }

    private RazorpayService getRazorpayService() {
        RazorpayService service = razorpayServiceProvider.getIfAvailable();
        if (service == null) {
            throw new PaymentException("Razorpay gateway is not configured");
        }
        return service;
    }

    private PaymentMethod parsePaymentMethod(String method) {
        if (method == null || method.isBlank()) {
            return null;
        }
        try {
            return PaymentMethod.valueOf(method.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private UUID requireBookingId(UUID bookingId) {
        if (bookingId == null) {
            throw new PaymentException("Booking ID is required");
        }
        return bookingId;
    }

    private String requiredText(JsonNode node, String field) {
        String value = node.path(field).asText(null);
        if (value == null || value.isBlank()) {
            throw new PaymentException("Missing Razorpay webhook field: " + field);
        }
        return value;
    }

    private void validateBookingFacts(Payment payment, UUID userId, BigDecimal amount) {
        if (!payment.getUserId().equals(userId)
                || payment.getAmount().compareTo(amount) != 0) {
            throw new PaymentException(
                    "booking.created conflicts with the existing payment");
        }
    }

    private void republishTerminalPayment(Payment payment) {
        if (payment.getStatus() == BookingPaymentStatus.SUCCESS) {
            eventPublisher.publishPaymentSucceeded(payment.getBookingId(), successData(payment));
        } else if (payment.getStatus() == BookingPaymentStatus.FAILED) {
            eventPublisher.publishPaymentFailed(
                    payment.getBookingId(),
                    "Payment previously failed",
                    failureData(payment.getId(), payment.getUserId(), payment.getRazorpayOrderId()));
        }
    }

    private Map<String, Object> successData(Payment payment) {
        Map<String, Object> data = commonPaymentData(payment);
        data.put("gatewayPaymentId", payment.getRazorpayPaymentId());
        data.put("method", payment.getMethod() == null ? null : payment.getMethod().name());
        return data;
    }

    private Map<String, Object> refundData(Payment payment) {
        return commonPaymentData(payment);
    }

    private Map<String, Object> commonPaymentData(Payment payment) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paymentId", payment.getId());
        data.put("userId", payment.getUserId());
        data.put("gatewayOrderId", payment.getRazorpayOrderId());
        data.put("amount", payment.getAmount());
        data.put("currency", payment.getCurrency());
        return data;
    }

    private Map<String, Object> failureData(
            UUID paymentId,
            UUID userId,
            String gatewayOrderId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("paymentId", paymentId);
        data.put("userId", userId);
        data.put("gatewayOrderId", gatewayOrderId);
        return data;
    }

    private CreateOrderResponse mapCreateOrderResponse(Payment payment) {
        return CreateOrderResponse.builder()
                .message(payment.getStatus() == BookingPaymentStatus.SUCCESS
                        ? "Payment already successful; no continuation is required"
                        : "Payment order ready for continuation")
                .razorpayOrderId(payment.getRazorpayOrderId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .build();
    }

    private PaymentResponse mapPaymentResponse(Payment payment) {
        return PaymentResponse.builder()
                .message(payment.getStatus() == BookingPaymentStatus.SUCCESS
                        ? "Payment successful" : "Payment status: " + payment.getStatus())
                .bookingId(payment.getBookingId())
                .razorpayOrderId(payment.getRazorpayOrderId())
                .razorpayPaymentId(payment.getRazorpayPaymentId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .status(payment.getStatus())
                .method(payment.getMethod())
                .build();
    }

    private RefundResponse mapRefundResponse(Payment payment) {
        return RefundResponse.builder()
                .message("Refund successful")
                .bookingId(payment.getBookingId())
                .paymentId(payment.getId())
                .status(payment.getStatus())
                .build();
    }
}
