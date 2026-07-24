package com.seatnova.paymentservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String PAYMENT_EXCHANGE = "seatnova.payment.exchange";
    public static final String BOOKING_EXCHANGE = "seatnova.booking.exchange";
    public static final String DEAD_LETTER_EXCHANGE = "seatnova.payment.dlx";

    public static final String BOOKING_CREATED_KEY = "booking.created";
    public static final String BOOKING_CANCELLED_KEY = "booking.cancelled";
    public static final String PAYMENT_SUCCEEDED_KEY = "payment.succeeded";
    public static final String PAYMENT_FAILED_KEY = "payment.failed";
    public static final String REFUND_COMPLETED_KEY = "refund.completed";
    public static final String REFUND_FAILED_KEY = "refund.failed";

    public static final String BOOKING_CREATED_QUEUE =
            "payment.booking-created.queue";
    public static final String BOOKING_CANCELLED_QUEUE =
            "payment.booking-cancelled.queue";
    public static final String BOOKING_CREATED_DEAD_QUEUE =
            BOOKING_CREATED_QUEUE + ".dead";
    public static final String BOOKING_CANCELLED_DEAD_QUEUE =
            BOOKING_CANCELLED_QUEUE + ".dead";

    @Bean
    TopicExchange paymentExchange() {
        return ExchangeBuilder.topicExchange(PAYMENT_EXCHANGE).durable(true).build();
    }

    @Bean
    TopicExchange bookingExchange() {
        return ExchangeBuilder.topicExchange(BOOKING_EXCHANGE).durable(true).build();
    }

    @Bean
    DirectExchange paymentDeadLetterExchange() {
        return ExchangeBuilder.directExchange(DEAD_LETTER_EXCHANGE).durable(true).build();
    }

    @Bean
    Queue bookingCreatedQueue() {
        return eventQueue(BOOKING_CREATED_QUEUE);
    }

    @Bean
    Queue bookingCancelledQueue() {
        return eventQueue(BOOKING_CANCELLED_QUEUE);
    }

    @Bean
    Queue bookingCreatedDeadQueue() {
        return QueueBuilder.durable(BOOKING_CREATED_DEAD_QUEUE).build();
    }

    @Bean
    Queue bookingCancelledDeadQueue() {
        return QueueBuilder.durable(BOOKING_CANCELLED_DEAD_QUEUE).build();
    }

    @Bean
    Binding bookingCreatedBinding() {
        return BindingBuilder.bind(bookingCreatedQueue())
                .to(bookingExchange()).with(BOOKING_CREATED_KEY);
    }

    @Bean
    Binding bookingCancelledBinding() {
        return BindingBuilder.bind(bookingCancelledQueue())
                .to(bookingExchange()).with(BOOKING_CANCELLED_KEY);
    }

    @Bean
    Binding bookingCreatedDeadBinding() {
        return BindingBuilder.bind(bookingCreatedDeadQueue())
                .to(paymentDeadLetterExchange()).with(BOOKING_CREATED_QUEUE);
    }

    @Bean
    Binding bookingCancelledDeadBinding() {
        return BindingBuilder.bind(bookingCancelledDeadQueue())
                .to(paymentDeadLetterExchange()).with(BOOKING_CANCELLED_QUEUE);
    }

    private Queue eventQueue(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(name)
                .build();
    }
}
