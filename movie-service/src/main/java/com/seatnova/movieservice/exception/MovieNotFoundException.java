package com.seatnova.movieservice.exception;

import java.util.UUID;

public class MovieNotFoundException extends RuntimeException {
    public MovieNotFoundException(UUID id) {
        super("Movie not found with id: " + id);
    }
}
