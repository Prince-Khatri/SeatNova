package com.seatnova.movieservice.exception;

public record ApiError(
        int status,
        String error,
        String message,
        String path
) {
}
