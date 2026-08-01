package com.seatnova.theatreservice.service;

import com.seatnova.theatreservice.controller.dto.ShowAvailabilityResponse;
import com.seatnova.theatreservice.controller.dto.ShowRequest;
import com.seatnova.theatreservice.entity.Screen;
import com.seatnova.theatreservice.entity.Seat;
import com.seatnova.theatreservice.entity.SeatType;
import com.seatnova.theatreservice.entity.Show;
import com.seatnova.theatreservice.entity.ShowStatus;
import com.seatnova.theatreservice.entity.Theatre;
import com.seatnova.theatreservice.exception.ConflictException;
import com.seatnova.theatreservice.repository.ScreenRepository;
import com.seatnova.theatreservice.repository.SeatRepository;
import com.seatnova.theatreservice.repository.ShowRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShowServiceTest {

    private ShowRepository showRepository;
    private ScreenRepository screenRepository;
    private MovieValidationService movieValidationService;
    private SeatRepository seatRepository;
    private SeatAvailabilityService seatAvailabilityService;
    private ShowService showService;

    @BeforeEach
    void setUp() {
        showRepository = mock(ShowRepository.class);
        screenRepository = mock(ScreenRepository.class);
        movieValidationService = mock(MovieValidationService.class);
        seatRepository = mock(SeatRepository.class);
        seatAvailabilityService = mock(SeatAvailabilityService.class);
        showService = new ShowService(
                showRepository,
                screenRepository,
                mock(ModelMapper.class),
                movieValidationService,
                seatRepository,
                seatAvailabilityService
        );
    }

    @Test
    void validatesOnlyActiveShowsUsingShowRepository() {
        UUID showId = UUID.randomUUID();
        when(showRepository.existsByIdAndStatus(showId, ShowStatus.ACTIVE)).thenReturn(true);

        assertTrue(showService.validateShow(showId));

        verify(showRepository).existsByIdAndStatus(showId, ShowStatus.ACTIVE);
        verify(seatRepository, never()).existsById(showId);
    }

    @Test
    void rejectsInvalidTimesAndNonPositivePriceBeforeCallingDependencies() {
        ShowRequest invalidTimes = request(
                LocalDateTime.now().plusHours(2),
                LocalDateTime.now().plusHours(1),
                BigDecimal.TEN
        );
        ShowRequest invalidPrice = request(
                LocalDateTime.now().plusHours(1),
                LocalDateTime.now().plusHours(2),
                BigDecimal.ZERO
        );

        assertThrows(IllegalArgumentException.class, () -> showService.createShow(invalidTimes));
        assertThrows(IllegalArgumentException.class, () -> showService.createShow(invalidPrice));

        verify(movieValidationService, never()).validateMovieExists(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void overlapCheckQueriesOnlyActiveShows() {
        ShowRequest request = request(
                LocalDateTime.now().plusHours(2),
                LocalDateTime.now().plusHours(4),
                BigDecimal.valueOf(250)
        );
        Screen screen = new Screen();
        screen.setId(request.getScreenId());
        Show activeShow = new Show();
        activeShow.setStartTime(request.getStartTime().plusMinutes(30));
        activeShow.setEndTime(request.getEndTime().plusMinutes(30));

        when(screenRepository.findById(request.getScreenId())).thenReturn(Optional.of(screen));
        when(showRepository.findByScreenIdAndStatus(request.getScreenId(), ShowStatus.ACTIVE))
                .thenReturn(List.of(activeShow));

        assertThrows(ConflictException.class, () -> showService.createShow(request));

        verify(showRepository).findByScreenIdAndStatus(request.getScreenId(), ShowStatus.ACTIVE);
        verify(showRepository, never()).findByScreenId(request.getScreenId());
    }

    @Test
    void availabilityIncludesHierarchySeatStatusAndAuthoritativeShowPrice() {
        UUID showId = UUID.randomUUID();
        UUID screenId = UUID.randomUUID();
        UUID theatreId = UUID.randomUUID();
        UUID seatId = UUID.randomUUID();
        BigDecimal price = new BigDecimal("325.00");

        Theatre theatre = new Theatre();
        theatre.setId(theatreId);
        theatre.setName("Nova Multiplex");
        theatre.setCity("Pune");
        theatre.setAddress("Central Avenue");

        Screen screen = new Screen();
        screen.setId(screenId);
        screen.setName("Screen 1");
        screen.setTotalSeats(1);
        screen.setTheatre(theatre);

        Show show = new Show();
        show.setId(showId);
        show.setMovieId(UUID.randomUUID());
        show.setScreen(screen);
        show.setStartTime(LocalDateTime.now().plusHours(1));
        show.setEndTime(LocalDateTime.now().plusHours(3));
        show.setLanguage("English");
        show.setStatus(ShowStatus.ACTIVE);
        show.setBasePrice(price);

        Seat seat = new Seat();
        seat.setId(seatId);
        seat.setScreen(screen);
        seat.setRowLabel("A");
        seat.setSeatNumber(1);
        seat.setSeatType(SeatType.PREMIUM);

        when(showRepository.findByIdAndStatus(showId, ShowStatus.ACTIVE)).thenReturn(Optional.of(show));
        when(seatRepository.findByScreenId(screenId)).thenReturn(List.of(seat));
        when(seatAvailabilityService.getStatus(showId, seatId)).thenReturn("HELD");

        ShowAvailabilityResponse response = showService.getAvailability(showId);

        assertEquals(showId, response.show().id());
        assertEquals(ShowStatus.ACTIVE, response.show().status());
        assertEquals(screenId, response.screen().id());
        assertEquals(theatreId, response.theatre().id());
        assertEquals("HELD", response.seats().getFirst().status());
        assertEquals(price, response.seats().getFirst().price());
        assertEquals(price, response.show().basePrice());
    }

    private ShowRequest request(LocalDateTime startTime, LocalDateTime endTime, BigDecimal basePrice) {
        ShowRequest request = new ShowRequest();
        request.setMovieId(UUID.randomUUID());
        request.setScreenId(UUID.randomUUID());
        request.setStartTime(startTime);
        request.setEndTime(endTime);
        request.setBasePrice(basePrice);
        return request;
    }
}
