package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.dto.BookingRequest;
import com.seatnova.bookingservice.dto.BookingResponse;
import com.seatnova.bookingservice.dto.ShowAvailability;
import com.seatnova.bookingservice.entity.Booking;
import com.seatnova.bookingservice.entity.BookingSeat;
import com.seatnova.bookingservice.entity.BookingStatus;
import com.seatnova.bookingservice.entity.PaymentStatus;
import com.seatnova.bookingservice.repository.BookingRepository;
import com.seatnova.bookingservice.exception.InvalidBookingRequestException;
import com.seatnova.bookingservice.service.BookingEventPublisher;
import com.seatnova.bookingservice.service.BookingService;
import com.seatnova.bookingservice.service.SeatLockService;
import com.seatnova.bookingservice.service.TheatreValidationService;
import com.seatnova.bookingservice.service.UserValidationService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
public class BookingServiceImpl implements BookingService {

    private static final Duration HOLD_DURATION = Duration.ofMinutes(10);

    private final BookingRepository bookingRepository;
    private final SeatLockService seatLockService;
    private final UserValidationService userValidationService;
    private final TheatreValidationService theatreValidationService;
    private final BookingEventPublisher bookingEventPublisher;

    public BookingServiceImpl(
            BookingRepository bookingRepository,
            SeatLockService seatLockService,
            @Qualifier("userDummyValidationService") UserValidationService userValidationService,
            TheatreValidationService theatreValidationService,
            BookingEventPublisher bookingEventPublisher) {
        this.bookingRepository = bookingRepository;
        this.seatLockService = seatLockService;
        this.userValidationService = userValidationService;
        this.theatreValidationService = theatreValidationService;
        this.bookingEventPublisher = bookingEventPublisher;
    }

    @Transactional
    @Override
    public BookingResponse reserveSeats(@Valid BookingRequest request) {
        if (!userValidationService.validateUserId(request.getUserId())) {
            throw new EntityNotFoundException("User doesn't exist with userId: " + request.getUserId());
        }

        List<UUID> requestedSeatIds = request.getSeatIds();
        Set<UUID> uniqueSeatIds = new HashSet<>(requestedSeatIds);
        if (uniqueSeatIds.size() != requestedSeatIds.size()) {
            throw new InvalidBookingRequestException("seatIds must be unique");
        }

        ShowAvailability availability = theatreValidationService.getAvailability(request.getShowId());
        validateAvailability(availability, requestedSeatIds);
        BigDecimal authoritativeTotal = availability.basePrice()
                .multiply(BigDecimal.valueOf(requestedSeatIds.size()));
        if (request.getTotalAmount().compareTo(authoritativeTotal) != 0) {
            throw new InvalidBookingRequestException(
                    "Submitted totalAmount does not match the current show price"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        Booking booking = new Booking(request);
        booking.setTotalAmount(authoritativeTotal);
        booking.setExpiresAt(now.plus(HOLD_DURATION));
        booking.setBookingStatus(BookingStatus.HOLD);
        booking.setPaymentStatus(PaymentStatus.PENDING);
        booking.setBookingSeats(request.getSeatIds().stream().map(seatId -> {
            BookingSeat bookingSeat = new BookingSeat();
            bookingSeat.setSeatId(seatId);
            bookingSeat.setBooking(booking);
            return bookingSeat;
        }).toList());

        Booking savedBooking = bookingRepository.saveAndFlush(booking);
        boolean locked = seatLockService.lockSeats(
                savedBooking.getShowId(),
                seatIds(savedBooking),
                savedBooking.getId(),
                HOLD_DURATION
        );
        if (!locked) {
            throw new IllegalStateException("One or more seats are not available");
        }
        releaseRedisHoldOnRollback(savedBooking);

        bookingEventPublisher.sendBookingExpiryEvent(savedBooking.getId(), HOLD_DURATION);
        bookingEventPublisher.sendPaymentEvent(
                savedBooking.getId(),
                savedBooking.getUserId(),
                savedBooking.getTotalAmount()
        );
        return new BookingResponse(savedBooking);
    }

    @Override
    public BookingResponse getBooking(UUID id) {
        return new BookingResponse(find(id));
    }

    @Override
    public List<BookingResponse> getUserBooking(UUID userId) {
        return bookingRepository.findByUserId(userId).stream().map(BookingResponse::new).toList();
    }

    @Transactional
    @Override
    public BookingResponse confirmBooking(UUID id) {
        Booking booking = findForUpdate(id);
        // #region agent log
        agentLog("initial", "H4", "BookingServiceImpl.java:135", "booking confirmation entered",
                "\"bookingId\":\"" + id + "\",\"bookingStatus\":\"" + booking.getBookingStatus()
                        + "\",\"paymentStatus\":\"" + booking.getPaymentStatus()
                        + "\",\"expiresAt\":\"" + booking.getExpiresAt()
                        + "\",\"expiredNow\":" + booking.getExpiresAt().isBefore(LocalDateTime.now()));
        // #endregion

        if (booking.getBookingStatus() == BookingStatus.CONFIRMED) {
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() == BookingStatus.CANCELLATION_PENDING) {
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() == BookingStatus.CANCELLED
                && booking.getPaymentStatus() == PaymentStatus.REFUNDED) {
            return new BookingResponse(booking);
        }

        boolean expired = booking.getBookingStatus() == BookingStatus.EXPIRED
                || booking.getBookingStatus() == BookingStatus.CANCELLED
                || booking.getExpiresAt().isBefore(LocalDateTime.now());
        if (expired) {
            seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
            booking.setBookingStatus(BookingStatus.CANCELLATION_PENDING);
            booking.setPaymentStatus(PaymentStatus.REFUND_PENDING);
            requestRefund(booking);
            return new BookingResponse(booking);
        }

        if (booking.getBookingStatus() != BookingStatus.HOLD) {
            return new BookingResponse(booking);
        }
        boolean seatsConfirmed = seatLockService.confirmSeats(
                booking.getShowId(), seatIds(booking), booking.getId());
        // #region agent log
        agentLog("initial", "H4", "BookingServiceImpl.java:170", "seat confirmation attempted",
                "\"bookingId\":\"" + id + "\",\"seatCount\":" + booking.getBookingSeats().size()
                        + ",\"seatsConfirmed\":" + seatsConfirmed);
        // #endregion
        if (!seatsConfirmed) {
            transitionToRefund(booking);
            return new BookingResponse(booking);
        }
        booking.setBookingStatus(BookingStatus.CONFIRMED);
        booking.setPaymentStatus(PaymentStatus.SUCCESSFUL);
        // #region agent log
        agentLog("initial", "H5", "BookingServiceImpl.java:181", "booking confirmation state updated",
                "\"bookingId\":\"" + id + "\",\"bookingStatus\":\"" + booking.getBookingStatus()
                        + "\",\"paymentStatus\":\"" + booking.getPaymentStatus() + "\"");
        // #endregion
        return new BookingResponse(booking);
    }

    @Transactional
    @Override
    public BookingResponse releaseBooking(UUID id) {
        Booking booking = findForUpdate(id);
        if (booking.getBookingStatus() != BookingStatus.HOLD) {
            return new BookingResponse(booking);
        }
        booking.setBookingStatus(BookingStatus.EXPIRED);
        booking.setPaymentStatus(PaymentStatus.FAILED);
        seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
        return new BookingResponse(booking);
    }

    @Transactional
    @Override
    public BookingResponse expireBooking(UUID id) {
        Booking booking = findForUpdate(id);
        if (booking.getBookingStatus() != BookingStatus.HOLD
                || booking.getExpiresAt().isAfter(LocalDateTime.now())) {
            return new BookingResponse(booking);
        }
        booking.setBookingStatus(BookingStatus.EXPIRED);
        booking.setPaymentStatus(PaymentStatus.ABORTED);
        seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
        return new BookingResponse(booking);
    }

    @Transactional
    @Override
    public BookingResponse cancelBooking(UUID id) {
        Booking booking = findForUpdate(id);

        if (booking.getBookingStatus() == BookingStatus.CANCELLATION_PENDING) {
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() == BookingStatus.CANCELLED
                || booking.getBookingStatus() == BookingStatus.EXPIRED) {
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() == BookingStatus.HOLD) {
            booking.setBookingStatus(BookingStatus.CANCELLED);
            booking.setPaymentStatus(PaymentStatus.ABORTED);
            seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() == BookingStatus.CONFIRMED
                || booking.getBookingStatus() == BookingStatus.REFUND_FAILED) {
            booking.setBookingStatus(BookingStatus.CANCELLATION_PENDING);
            booking.setPaymentStatus(PaymentStatus.REFUND_PENDING);
            requestRefund(booking);
        }
        return new BookingResponse(booking);
    }

    @Transactional
    @Override
    public BookingResponse completeRefund(UUID id) {
        Booking booking = findForUpdate(id);
        if (booking.getPaymentStatus() == PaymentStatus.REFUNDED) {
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() != BookingStatus.CANCELLATION_PENDING
                && booking.getBookingStatus() != BookingStatus.REFUND_FAILED) {
            return new BookingResponse(booking);
        }
        booking.setBookingStatus(BookingStatus.CANCELLED);
        booking.setPaymentStatus(PaymentStatus.REFUNDED);
        if (!seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId())) {
            log.info("Refund completed after booking {} had already lost its Redis seat ownership", booking.getId());
        }
        return new BookingResponse(booking);
    }

    @Transactional
    @Override
    public BookingResponse failRefund(UUID id) {
        Booking booking = findForUpdate(id);
        if (booking.getPaymentStatus() == PaymentStatus.REFUNDED
                || booking.getPaymentStatus() == PaymentStatus.REFUND_FAILED) {
            return new BookingResponse(booking);
        }
        if (booking.getBookingStatus() == BookingStatus.CANCELLATION_PENDING) {
            booking.setBookingStatus(BookingStatus.REFUND_FAILED);
            booking.setPaymentStatus(PaymentStatus.REFUND_FAILED);
        }
        return new BookingResponse(booking);
    }

    private void requestRefund(Booking booking) {
        bookingEventPublisher.sendPaymentCancelEvent(
                booking.getId(),
                booking.getUserId(),
                booking.getTotalAmount()
        );
    }

    private void validateAvailability(ShowAvailability availability, List<UUID> requestedSeatIds) {
        if (!"ACTIVE".equalsIgnoreCase(availability.status())) {
            throw new InvalidBookingRequestException("Show is not active");
        }
        if (!availability.startTime().isAfter(LocalDateTime.now())) {
            throw new InvalidBookingRequestException("Show has already started");
        }
        if (!availability.seatIds().containsAll(requestedSeatIds)) {
            throw new InvalidBookingRequestException("One or more seats do not belong to the show's screen");
        }
    }

    private void transitionToRefund(Booking booking) {
        seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
        booking.setBookingStatus(BookingStatus.CANCELLATION_PENDING);
        booking.setPaymentStatus(PaymentStatus.REFUND_PENDING);
        requestRefund(booking);
    }

    private Booking find(UUID id) {
        return bookingRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + id));
    }

    private Booking findForUpdate(UUID id) {
        return bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Booking not found with id: " + id));
    }

    private List<UUID> seatIds(Booking booking) {
        return booking.getBookingSeats().stream().map(BookingSeat::getSeatId).toList();
    }

    private void releaseRedisHoldOnRollback(Booking booking) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
                }
            }
        });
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
            // Debug instrumentation must never affect booking transitions.
        }
    }
}
