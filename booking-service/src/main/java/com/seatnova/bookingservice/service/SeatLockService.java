package com.seatnova.bookingservice.service;

import java.util.List;
import java.util.UUID;

public interface SeatLockService {

    boolean lockSeats(UUID showId, List<UUID> seatIds, UUID bookingId);

    boolean releaseSeats(UUID showId, List<UUID> seatIds, UUID bookingId);

    boolean confirmSeats(UUID showId, List<UUID> seatIds, UUID bookingId);

}