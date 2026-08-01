package com.seatnova.bookingservice.controller;

import com.seatnova.bookingservice.exception.InvalidBookingRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void invalidBookingReturnsStructuredBadRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/bookings");

        var response = handler.badRequest(
                new InvalidBookingRequestException("seatIds must be unique"),
                request
        );

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals(400, response.getBody().status());
        assertEquals("seatIds must be unique", response.getBody().message());
        assertEquals("/bookings", response.getBody().path());
    }
}
