package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.config.RabbitMQConfig;
import com.seatnova.bookingservice.service.BookingService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentEventConsumer {
    private final BookingService bookingService;
    private final ProcessedEventService processedEventService;

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_SUCCEEDED_QUEUE)
    public void processPaymentSuccess(Map<String, Object> event) {
        // #region agent log
        agentLog("initial", "H2", "PaymentEventConsumer.java:22", "payment success event received",
                "\"eventId\":\"" + event.get("eventId") + "\",\"eventType\":\""
                        + event.get("eventType") + "\",\"bookingId\":\"" + event.get("bookingId") + "\"");
        // #endregion
        processedEventService.process(
                event,
                RabbitMQConfig.PAYMENT_SUCCEEDED_KEY,
                bookingService::confirmBooking
        );
    }

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_FAILED_QUEUE)
    public void processPaymentFailure(Map<String, Object> event) {
        processedEventService.process(
                event,
                RabbitMQConfig.PAYMENT_FAILED_KEY,
                bookingService::releaseBooking
        );
    }

    @RabbitListener(queues = RabbitMQConfig.REFUND_COMPLETED_QUEUE)
    public void processRefundCompleted(Map<String, Object> event) {
        processedEventService.process(
                event,
                RabbitMQConfig.REFUND_COMPLETED_KEY,
                bookingService::completeRefund
        );
    }

    @RabbitListener(queues = RabbitMQConfig.REFUND_FAILED_QUEUE)
    public void processRefundFailed(Map<String, Object> event) {
        processedEventService.process(
                event,
                RabbitMQConfig.REFUND_FAILED_KEY,
                bookingService::failRefund
        );
    }

    private static void agentLog(String runId, String hypothesisId, String location, String message, String data) {
        try {
            Files.writeString(
                    Path.of("/Users/prince-khatri/Documents/Learning/seatnova/.cursor/debug-e8e1e2.log"),
                    "{\"sessionId\":\"e8e1e2\",\"runId\":\"" + runId + "\",\"hypothesisId\":\""
                            + hypothesisId + "\",\"location\":\"" + location + "\",\"message\":\""
                            + message + "\",\"data\":{" + data + "},\"timestamp\":"
                            + System.currentTimeMillis() + "}\n",
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (Exception ignored) {
            // Debug instrumentation must never affect event consumption.
        }
    }
}
