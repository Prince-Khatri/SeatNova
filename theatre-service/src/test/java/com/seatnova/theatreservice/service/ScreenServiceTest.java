package com.seatnova.theatreservice.service;

import com.seatnova.theatreservice.controller.dto.SeatRequest;
import com.seatnova.theatreservice.entity.Screen;
import com.seatnova.theatreservice.entity.Seat;
import com.seatnova.theatreservice.entity.SeatType;
import com.seatnova.theatreservice.exception.ConflictException;
import com.seatnova.theatreservice.repository.ScreenRepository;
import com.seatnova.theatreservice.repository.SeatRepository;
import com.seatnova.theatreservice.repository.ShowRepository;
import com.seatnova.theatreservice.repository.TheatreRepository;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ScreenServiceTest {

    @Test
    void rejectsDuplicateSeatNumberAlreadyOnScreen() {
        ScreenRepository screenRepository = mock(ScreenRepository.class);
        TheatreRepository theatreRepository = mock(TheatreRepository.class);
        SeatRepository seatRepository = mock(SeatRepository.class);
        ShowRepository showRepository = mock(ShowRepository.class);
        ModelMapper modelMapper = mock(ModelMapper.class);
        SeatAvailabilityService seatAvailabilityService = mock(SeatAvailabilityService.class);
        ScreenService service = new ScreenService(
                screenRepository,
                theatreRepository,
                seatRepository,
                showRepository,
                modelMapper,
                seatAvailabilityService
        );

        UUID screenId = UUID.randomUUID();
        Screen screen = new Screen();
        screen.setId(screenId);
        Seat existingSeat = new Seat();
        existingSeat.setSeatNumber(7);
        SeatRequest request = new SeatRequest();
        request.setRowLabel("B");
        request.setSeatNumber(7);
        request.setSeatType(SeatType.STANDARD);
        Seat mappedSeat = new Seat();
        mappedSeat.setRowLabel("B");
        mappedSeat.setSeatNumber(7);
        mappedSeat.setSeatType(SeatType.STANDARD);

        when(screenRepository.findById(screenId)).thenReturn(Optional.of(screen));
        when(seatRepository.findByScreenId(screenId)).thenReturn(List.of(existingSeat));
        when(modelMapper.map(request, Seat.class)).thenReturn(mappedSeat);

        assertThrows(ConflictException.class, () -> service.addSeats(screenId, List.of(request)));

        verify(seatRepository, never()).saveAllAndFlush(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsDuplicateSeatNumbersWithinSameRequest() {
        ScreenRepository screenRepository = mock(ScreenRepository.class);
        SeatRepository seatRepository = mock(SeatRepository.class);
        ModelMapper modelMapper = mock(ModelMapper.class);
        ScreenService service = new ScreenService(
                screenRepository,
                mock(TheatreRepository.class),
                seatRepository,
                mock(ShowRepository.class),
                modelMapper,
                mock(SeatAvailabilityService.class)
        );

        UUID screenId = UUID.randomUUID();
        Screen screen = new Screen();
        screen.setId(screenId);
        SeatRequest first = seatRequest(4);
        SeatRequest second = seatRequest(4);
        Seat firstSeat = seat(4);
        Seat secondSeat = seat(4);

        when(screenRepository.findById(screenId)).thenReturn(Optional.of(screen));
        when(seatRepository.findByScreenId(screenId)).thenReturn(List.of());
        when(modelMapper.map(first, Seat.class)).thenReturn(firstSeat);
        when(modelMapper.map(second, Seat.class)).thenReturn(secondSeat);

        assertThrows(ConflictException.class, () -> service.addSeats(screenId, List.of(first, second)));

        verify(seatRepository, never()).saveAllAndFlush(org.mockito.ArgumentMatchers.any());
    }

    private SeatRequest seatRequest(int number) {
        SeatRequest request = new SeatRequest();
        request.setRowLabel("A");
        request.setSeatNumber(number);
        request.setSeatType(SeatType.STANDARD);
        return request;
    }

    private Seat seat(int number) {
        Seat seat = new Seat();
        seat.setRowLabel("A");
        seat.setSeatNumber(number);
        seat.setSeatType(SeatType.STANDARD);
        return seat;
    }
}
