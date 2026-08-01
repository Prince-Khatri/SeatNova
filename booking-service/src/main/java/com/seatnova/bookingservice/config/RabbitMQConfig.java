package com.seatnova.bookingservice.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskExecutor;

@Configuration
public class RabbitMQConfig {

    // Exchanges
    public static final String BOOKING_EXCHANGE = "seatnova.booking.exchange";
    public static final String BOOKING_EXPIRY_EXCHANGE = "seatnova.booking.expiry.exchange";
    public static final String BOOKING_DELAY_EXCHANGE = "seatnova.booking.delay.exchange";
    public static final String PAYMENT_EXCHANGE = "seatnova.payment.exchange";
    public static final String DEAD_LETTER_EXCHANGE = "seatnova.booking.dlx";

    // Queues (owned by Booking Service)
    public static final String PAYMENT_SUCCEEDED_QUEUE = "booking.payment-succeeded.queue";
    public static final String PAYMENT_FAILED_QUEUE = "booking.payment-failed.queue";
    public static final String REFUND_COMPLETED_QUEUE = "booking.refund-completed.queue";
    public static final String REFUND_FAILED_QUEUE = "booking.refund-failed.queue";
    public static final String BOOKING_EXPIRY_QUEUE = "seatnova.booking.expiry.queue";
    public static final String BOOKING_DELAY_QUEUE = "seatnova.booking.delay.queue";
    public static final String DEAD_LETTER_QUEUE = "seatnova.booking.dead-letter.queue";

    // Booking Events
    public static final String BOOKING_CREATED_KEY = "booking.created";
    public static final String BOOKING_CANCELLED_KEY = "booking.cancelled";
    public static final String BOOKING_EXPIRY_KEY = "booking.expiry";
    public static final String BOOKING_DELAY_KEY = "booking.expiry.delay";

    // Payment Events
    public static final String PAYMENT_SUCCEEDED_KEY = "payment.succeeded";
    public static final String PAYMENT_FAILED_KEY = "payment.failed";
    public static final String REFUND_COMPLETED_KEY = "refund.completed";
    public static final String REFUND_FAILED_KEY = "refund.failed";

    @Bean
    public TopicExchange bookingExchange() {
        return ExchangeBuilder
                .topicExchange(BOOKING_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public TopicExchange bookingExpiryExchange(){
        return ExchangeBuilder
                .topicExchange(BOOKING_EXPIRY_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public Queue bookingExpiryQueue(){
        return QueueBuilder
                .durable(BOOKING_EXPIRY_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .build();
    }

    @Bean
    public Binding bookingExpiryBinder(Queue bookingExpiryQueue, TopicExchange bookingExpiryExchange){
        return BindingBuilder
                .bind(bookingExpiryQueue)
                .to(bookingExpiryExchange)
                .with(BOOKING_EXPIRY_KEY);
    }

    @Bean
    public TopicExchange bookingDelayExchange(){
        return ExchangeBuilder
                .topicExchange(BOOKING_DELAY_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public Queue bookingDelayQueue(){
        return QueueBuilder
                .durable(BOOKING_DELAY_QUEUE)
                .deadLetterExchange(BOOKING_EXPIRY_EXCHANGE)
                .deadLetterRoutingKey(BOOKING_EXPIRY_KEY)
                .build();
    }

    @Bean Binding bookingDealyBinding(Queue bookingDelayQueue, TopicExchange bookingDelayExchange){
        return BindingBuilder
                .bind(bookingDelayQueue)
                .to(bookingDelayExchange)
                .with(BOOKING_DELAY_KEY);
    }


    @Bean
    public TopicExchange paymentExchange() {
        return ExchangeBuilder
                .topicExchange(PAYMENT_EXCHANGE)
                .durable(true)
                .build();
    }

    @Bean
    public Queue paymentSucceededQueue() {
        return QueueBuilder
                .durable(PAYMENT_SUCCEEDED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .build();
    }

    @Bean
    public Queue paymentFailedQueue() {
        return QueueBuilder
                .durable(PAYMENT_FAILED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .build();
    }

    @Bean
    public Queue refundCompletedQueue() {
        return QueueBuilder.durable(REFUND_COMPLETED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .build();
    }

    @Bean
    public Queue refundFailedQueue() {
        return QueueBuilder.durable(REFUND_FAILED_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .build();
    }

    @Bean
    public FanoutExchange deadLetterExchange() {
        return ExchangeBuilder.fanoutExchange(DEAD_LETTER_EXCHANGE).durable(true).build();
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DEAD_LETTER_QUEUE).build();
    }

    @Bean
    public Binding deadLetterBinding(Queue deadLetterQueue, FanoutExchange deadLetterExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange);
    }

    @Bean
    public Binding paymentSucceededBinding(
            Queue paymentSucceededQueue,
            TopicExchange paymentExchange) {

        return BindingBuilder.bind(paymentSucceededQueue)
                .to(paymentExchange)
                .with(PAYMENT_SUCCEEDED_KEY);
    }

    @Bean
    public Binding paymentFailedBinding(
            Queue paymentFailedQueue,
            TopicExchange paymentExchange) {

        return BindingBuilder.bind(paymentFailedQueue)
                .to(paymentExchange)
                .with(PAYMENT_FAILED_KEY);
    }

    @Bean
    public Binding refundCompletedBinding(Queue refundCompletedQueue, TopicExchange paymentExchange) {
        return BindingBuilder.bind(refundCompletedQueue)
                .to(paymentExchange)
                .with(REFUND_COMPLETED_KEY);
    }

    @Bean
    public Binding refundFailedBinding(Queue refundFailedQueue, TopicExchange paymentExchange) {
        return BindingBuilder.bind(refundFailedQueue)
                .to(paymentExchange)
                .with(REFUND_FAILED_KEY);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            JacksonJsonMessageConverter converter,
            @Qualifier("applicationTaskExecutor") ObjectProvider<TaskExecutor> taskExecutor,
            @Value("${spring.rabbitmq.listener.simple.auto-startup:true}") boolean autoStartup) {

        SimpleRabbitListenerContainerFactory factory =
                new SimpleRabbitListenerContainerFactory();

        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(converter);
        factory.setAutoStartup(autoStartup);
        factory.setDefaultRequeueRejected(false);
        taskExecutor.ifAvailable(factory::setTaskExecutor);

        return factory;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(
            ConnectionFactory connectionFactory,
            JacksonJsonMessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        template.setMandatory(true);
        return template;
    }

    @Bean
    public JacksonJsonMessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }
}