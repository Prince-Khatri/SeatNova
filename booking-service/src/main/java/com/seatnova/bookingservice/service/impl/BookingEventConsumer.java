package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.config.RabbitMQConfig;
import com.seatnova.bookingservice.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class BookingEventConsumer {
    private final BookingService bookingService;

    @RabbitListener(queues = RabbitMQConfig.BOOKING_EXPIRY_QUEUE)
    public void processExpiryBooking(Map<String, Object> event){
        bookingService.expireBooking(
                EventEnvelope.bookingId(event, RabbitMQConfig.BOOKING_EXPIRY_KEY)
        );
    }
}
