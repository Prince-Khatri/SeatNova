package com.seatnova.bookingservice.service.impl;

import tools.jackson.databind.JsonNode;
import com.seatnova.bookingservice.dto.ShowAvailability;
import com.seatnova.bookingservice.exception.DownstreamServiceException;
import com.seatnova.bookingservice.service.TheatreValidationService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Service
public class TheatreValidationServiceImpl implements TheatreValidationService {
    private final WebClient theatreClient;

    public TheatreValidationServiceImpl(WebClient.Builder webClientBuilder) {
        this.theatreClient = webClientBuilder
                .baseUrl("http://THEATRE-SERVICE")
                .build();
    }

    @Override
    public ShowAvailability getAvailability(UUID showId) {
        try {
            JsonNode response = theatreClient
                    .get()
                    .uri("/api/v1/shows/{showId}/availability", showId)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();
            if (response == null) {
                throw new DownstreamServiceException("Theatre service returned an empty availability response", null);
            }
            return parseAvailability(response, showId);
        } catch (WebClientResponseException exception) {
            if (exception.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new EntityNotFoundException("Show not found with id: " + showId);
            }
            throw new DownstreamServiceException(
                    "Theatre service rejected availability lookup for show " + showId,
                    exception
            );
        } catch (WebClientException exception) {
            throw new DownstreamServiceException(
                    "Theatre service is unavailable for show " + showId,
                    exception
            );
        }
    }

    ShowAvailability parseAvailability(JsonNode response, UUID requestedShowId) {
        JsonNode show = response.has("show") && response.get("show").isObject()
                ? response.get("show")
                : response;
        try {
            UUID showId = uuid(show, "showId", uuid(show, "id", requestedShowId));
            UUID screenId = uuid(show, "screenId", null);
            if (screenId == null && response.path("screen").isObject()) {
                screenId = uuid(response.get("screen"), "id", null);
            }
            LocalDateTime startTime = LocalDateTime.parse(requiredText(show, "startTime"));
            String status = requiredText(show, "status");
            BigDecimal basePrice = show.path("basePrice").decimalValue();
            if (screenId == null || basePrice.signum() <= 0) {
                throw new IllegalArgumentException("Missing screenId or positive basePrice");
            }
            return new ShowAvailability(
                    showId,
                    screenId,
                    startTime,
                    status,
                    basePrice,
                    readSeatIds(response)
            );
        } catch (IllegalArgumentException exception) {
            throw new DownstreamServiceException(
                    "Theatre service returned an invalid availability response for show " + requestedShowId,
                    exception
            );
        }
    }

    private Set<UUID> readSeatIds(JsonNode response) {
        JsonNode seats = response.has("seatIds") ? response.get("seatIds") : response.get("seats");
        if (seats == null && response.has("show")) {
            JsonNode show = response.get("show");
            seats = show.has("seatIds") ? show.get("seatIds") : show.get("seats");
        }
        if (seats == null || !seats.isArray()) {
            throw new IllegalArgumentException("Missing seats");
        }
        Set<UUID> seatIds = new LinkedHashSet<>();
        seats.forEach(seat -> {
            String value;
            if (seat.isTextual()) {
                value = seat.textValue();
            } else {
                JsonNode id = seat.has("seatId") ? seat.get("seatId") : seat.get("id");
                if (id == null || !id.isTextual()) {
                    throw new IllegalArgumentException("Seat is missing id");
                }
                value = id.textValue();
            }
            seatIds.add(UUID.fromString(value));
        });
        return seatIds;
    }

    private String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual() || value.textValue().isBlank()) {
            throw new IllegalArgumentException("Missing " + field);
        }
        return value.textValue();
    }

    private UUID uuid(JsonNode node, String field, UUID fallback) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? fallback : UUID.fromString(value.asText());
    }
}
