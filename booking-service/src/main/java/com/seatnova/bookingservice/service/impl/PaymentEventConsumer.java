package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.config.RabbitMQConfig;
import com.seatnova.bookingservice.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {
    private final BookingService bookingService;

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_SUCCEEDED_QUEUE)
    public void processPaymentSuccess(Map<String, Object> event) {
        bookingService.confirmBooking(
                EventEnvelope.bookingId(event, RabbitMQConfig.PAYMENT_SUCCEEDED_KEY)
        );
    }

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_FAILED_QUEUE)
    public void processPaymentFailure(Map<String, Object> event) {
        bookingService.releaseBooking(
                EventEnvelope.bookingId(event, RabbitMQConfig.PAYMENT_FAILED_KEY)
        );
    }

    @RabbitListener(queues = RabbitMQConfig.REFUND_COMPLETED_QUEUE)
    public void processRefundCompleted(Map<String, Object> event) {
        bookingService.completeRefund(
                EventEnvelope.bookingId(event, RabbitMQConfig.REFUND_COMPLETED_KEY)
        );
    }

    @RabbitListener(queues = RabbitMQConfig.REFUND_FAILED_QUEUE)
    public void processRefundFailed(Map<String, Object> event) {
        bookingService.failRefund(
                EventEnvelope.bookingId(event, RabbitMQConfig.REFUND_FAILED_KEY)
        );
    }
}
