package com.seatnova.paymentservice.controller;

import com.seatnova.paymentservice.dto.CreateOrderRequest;
import com.seatnova.paymentservice.dto.RefundRequest;
import com.seatnova.paymentservice.service.InvalidPaymentException;
import com.seatnova.paymentservice.service.PaymentNotFoundException;
import com.seatnova.paymentservice.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentControllerTest {

    private final PaymentService paymentService = mock(PaymentService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new PaymentController(paymentService))
                .setControllerAdvice(new PaymentExceptionHandler())
                .build();
    }

    @Test
    void lookupBeforeInitializationReturnsConsistentJson404() throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(paymentService.createOrder(any(CreateOrderRequest.class)))
                .thenThrow(new PaymentNotFoundException(
                        "Payment order is not initialized"));

        mockMvc.perform(post("/payments/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bookingId + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message")
                        .value("Payment order is not initialized"))
                .andExpect(jsonPath("$.path").value("/payments/order"));
    }

    @Test
    void invalidRefundStateReturnsConsistentJson409() throws Exception {
        UUID bookingId = UUID.randomUUID();
        when(paymentService.refundPayment(any(RefundRequest.class)))
                .thenThrow(new InvalidPaymentException(
                        "Only SUCCESS payments can be refunded"));

        mockMvc.perform(post("/payments/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"" + bookingId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("Only SUCCESS payments can be refunded"));
    }

    @Test
    void validationFailureReturnsJson400() throws Exception {
        mockMvc.perform(post("/payments/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("bookingId must not be null"));
    }
}
