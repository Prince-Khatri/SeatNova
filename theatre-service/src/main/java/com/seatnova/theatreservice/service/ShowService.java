package com.seatnova.theatreservice.service;

import com.seatnova.theatreservice.controller.dto.ShowRequest;
import com.seatnova.theatreservice.controller.dto.ShowResponse;
import com.seatnova.theatreservice.controller.dto.ShowAvailabilityResponse;
import com.seatnova.theatreservice.entity.Screen;
import com.seatnova.theatreservice.entity.Seat;
import com.seatnova.theatreservice.entity.Show;
import com.seatnova.theatreservice.entity.ShowStatus;
import com.seatnova.theatreservice.entity.Theatre;
import com.seatnova.theatreservice.exception.ConflictException;
import com.seatnova.theatreservice.exception.ResourceNotFoundException;
import com.seatnova.theatreservice.repository.ScreenRepository;
import com.seatnova.theatreservice.repository.SeatRepository;
import com.seatnova.theatreservice.repository.ShowRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ShowService {
    private final ShowRepository showRepository;
    private final ScreenRepository screenRepository;
    private final ModelMapper modelMapper;
    private final MovieValidationService movieValidationService;
    private final SeatRepository seatRepository;
    private final SeatAvailabilityService seatAvailabilityService;

    @Transactional
    public ShowResponse createShow(ShowRequest request) {
        validateShowRequest(request);
        movieValidationService.validateMovieExists(request.getMovieId());

        Screen screen = screenRepository.findById(request.getScreenId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Screen not found with id: " + request.getScreenId()));

        List<Show> existingShows = showRepository.findByScreenIdAndStatus(
                request.getScreenId(), ShowStatus.ACTIVE);

        boolean isOverlapping = existingShows.stream().anyMatch(s ->
                request.getStartTime().isBefore(s.getEndTime()) &&
                        request.getEndTime().isAfter(s.getStartTime())
        );

        if (isOverlapping) {
            throw new ConflictException("Show timings overlap with an existing active show.");
        }

        Show show = modelMapper.map(request, Show.class);
        show.setScreen(screen);
        show.setStatus(ShowStatus.ACTIVE);

        Show savedShow = showRepository.saveAndFlush(show);
        seatAvailabilityService.initializeSeats(
                savedShow.getId(),
                seatRepository.findByScreenId(screen.getId())
        );
        return mapToResponse(savedShow);
    }

    @Transactional
    public void cancelShow(UUID showId) {
        Show show = showRepository.findById(showId)
                .orElseThrow(() -> new ResourceNotFoundException("Show not found with id: " + showId));
        show.setStatus(ShowStatus.CANCELLED);
        showRepository.save(show);
    }

    @Transactional(readOnly = true)
    public List<ShowResponse> getShowsByMovie(UUID movieId) {
        return showRepository.findByMovieId(movieId).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ShowResponse> getShowsByCity(String city) {
        return showRepository.findByScreen_Theatre_City(city).stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShowResponse getShow(UUID id) {
        return mapToResponse(showRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Show not found with id: " + id)));
    }

    @Transactional(readOnly = true)
    public ShowAvailabilityResponse getAvailability(UUID id) {
        String debugStage = "show-lookup";
        // #region agent log
        debugLog("H1", "ShowService.java:104", "Availability lookup entered",
                "{\"showId\":\"" + id + "\"}");
        // #endregion
        try {
            Show show = showRepository.findByIdAndStatus(id, ShowStatus.ACTIVE)
                    .orElseThrow(() -> new ResourceNotFoundException("Active show not found with id: " + id));

            debugStage = "hierarchy-load";
            Screen screen = show.getScreen();
            Theatre theatre = screen.getTheatre();
            // #region agent log
            debugLog("H1,H2", "ShowService.java:116", "Show hierarchy loaded",
                    "{\"showId\":\"" + show.getId() + "\",\"screenId\":\"" + screen.getId()
                            + "\",\"theatreId\":\"" + theatre.getId() + "\"}");
            // #endregion

            debugStage = "seat-query";
            List<Seat> screenSeats = seatRepository.findByScreenId(screen.getId());
            // #region agent log
            debugLog("H3", "ShowService.java:125", "Screen seats loaded",
                    "{\"screenId\":\"" + screen.getId() + "\",\"seatCount\":" + screenSeats.size() + "}");
            // #endregion

            debugStage = "redis-status-lookup";
            List<ShowAvailabilityResponse.SeatAvailability> seats = screenSeats.stream()
                    .map(seat -> mapAvailability(show, seat))
                    .toList();

            debugStage = "response-build";
            ShowAvailabilityResponse response = new ShowAvailabilityResponse(
                    new ShowAvailabilityResponse.ShowDetails(
                            show.getId(),
                            show.getMovieId(),
                            show.getStartTime(),
                            show.getEndTime(),
                            show.getLanguage(),
                            show.getStatus(),
                            show.getBasePrice()
                    ),
                    new ShowAvailabilityResponse.ScreenDetails(screen.getId(), screen.getName(), screen.getTotalSeats()),
                    new ShowAvailabilityResponse.TheatreDetails(
                            theatre.getId(), theatre.getName(), theatre.getCity(), theatre.getAddress()),
                    seats
            );
            // #region agent log
            debugLog("H4,H5", "ShowService.java:151", "Availability response built",
                    "{\"showId\":\"" + show.getId() + "\",\"seatCount\":" + seats.size() + "}");
            // #endregion
            return response;
        } catch (RuntimeException exception) {
            // #region agent log
            debugLog("H1,H2,H3,H4", "ShowService.java:158", "Availability lookup failed",
                    "{\"stage\":\"" + jsonEscape(debugStage) + "\",\"exception\":\""
                            + jsonEscape(exception.getClass().getName()) + "\",\"detail\":\""
                            + jsonEscape(exception.getMessage()) + "\"}");
            // #endregion
            throw exception;
        }
    }

    public List<ShowResponse> getAllShows() {
        return showRepository.findAll().stream()
                .map(this :: mapToResponse)
                .toList();
    }
    private ShowResponse mapToResponse(Show show) {
        ShowResponse response = modelMapper.map(show, ShowResponse.class);
        response.setScreenId(show.getScreen().getId());
        return response;
    }

    public Boolean validateShow(UUID id) {
        return showRepository.existsByIdAndStatus(id, ShowStatus.ACTIVE);
    }

    private ShowAvailabilityResponse.SeatAvailability mapAvailability(Show show, Seat seat) {
        return new ShowAvailabilityResponse.SeatAvailability(
                seat.getId(),
                seat.getRowLabel(),
                seat.getSeatNumber(),
                seat.getSeatType(),
                seatAvailabilityService.getStatus(show.getId(), seat.getId()),
                show.getBasePrice()
        );
    }

    private void validateShowRequest(ShowRequest request) {
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new IllegalArgumentException("Start time and end time are required");
        }
        if (!request.getStartTime().isBefore(request.getEndTime())) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
        if (!request.getStartTime().isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Start time must be in the future");
        }
        if (request.getBasePrice() == null || request.getBasePrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Base price must be greater than zero");
        }
    }

    private static void debugLog(String hypothesisId, String location, String message, String data) {
        String payload = "{\"sessionId\":\"8efa2e\",\"runId\":\"pre-fix\",\"hypothesisId\":\""
                + hypothesisId + "\",\"location\":\"" + location + "\",\"message\":\"" + message
                + "\",\"data\":" + data + ",\"timestamp\":" + System.currentTimeMillis() + "}\n";
        try {
            Files.writeString(Path.of("/Users/prince-khatri/Documents/Learning/seatnova/.cursor/debug-8efa2e.log"),
                    payload, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
    }

    private static String jsonEscape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r");
    }
}
