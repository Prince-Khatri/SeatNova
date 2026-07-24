package com.seatnova.paymentservice.event.consumer;

import com.seatnova.paymentservice.config.RabbitMQConfig;
import com.seatnova.paymentservice.dto.CreateOrderRequest;
import com.seatnova.paymentservice.dto.RefundRequest;
import com.seatnova.paymentservice.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class BookingEventConsumer {
    private final PaymentService paymentService;

    @RabbitListener(queues = RabbitMQConfig.BOOKING_CREATED_QUEUE)
    public void bookingCreatedEvent(Map<String, Object> event){
        paymentService.createOrder(
                new CreateOrderRequest((UUID) event.get("bookingId"))
        );
    }

    @RabbitListener(queues = RabbitMQConfig.BOOKING_CANCELLED_QUEUE)
    public void bookingCancelled(Map<String, Object> event){
        paymentService.refundPayment(
                new RefundRequest((UUID) event.get("bookingId"))
        );
    }

}
