package com.seatnova.bookingservice.service.impl;

import com.seatnova.bookingservice.dto.BookingRequest;
import com.seatnova.bookingservice.dto.BookingResponse;
import com.seatnova.bookingservice.entity.Booking;
import com.seatnova.bookingservice.entity.BookingSeat;
import com.seatnova.bookingservice.entity.BookingStatus;
import com.seatnova.bookingservice.entity.PaymentStatus;
import com.seatnova.bookingservice.repository.BookingRepository;
import com.seatnova.bookingservice.service.BookingEventPublisher;
import com.seatnova.bookingservice.service.BookingService;
import com.seatnova.bookingservice.service.SeatLockService;
import com.seatnova.bookingservice.service.UserValidationService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@Slf4j
public class BookingServiceImpl implements BookingService {

    private static final Duration HOLD_DURATION = Duration.ofMinutes(10);

    private final BookingRepository bookingRepository;
    private final SeatLockService seatLockService;
    private final UserValidationService userValidationService;
    private final BookingEventPublisher bookingEventPublisher;

    public BookingServiceImpl(
            BookingRepository bookingRepository,
            SeatLockService seatLockService,
            @Qualifier("userDummyValidationService") UserValidationService userValidationService,
            BookingEventPublisher bookingEventPublisher) {
        this.bookingRepository = bookingRepository;
        this.seatLockService = seatLockService;
        this.userValidationService = userValidationService;
        this.bookingEventPublisher = bookingEventPublisher;
    }

    @Transactional
    @Override
    public BookingResponse reserveSeats(@Valid BookingRequest request) {
        if (!userValidationService.validateUserId(request.getUserId())) {
            throw new EntityNotFoundException("User doesn't exist with userId: " + request.getUserId());
        }

        Booking booking = new Booking(request);
        booking.setExpiresAt(LocalDateTime.now().plus(HOLD_DURATION));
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
                savedBooking.getId()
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
        if (!seatLockService.confirmSeats(booking.getShowId(), seatIds(booking), booking.getId())) {
            throw new IllegalStateException("Booking no longer owns all held seats");
        }
        booking.setBookingStatus(BookingStatus.CONFIRMED);
        booking.setPaymentStatus(PaymentStatus.SUCESSFUL);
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
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    seatLockService.releaseSeats(booking.getShowId(), seatIds(booking), booking.getId());
                }
            }
        });
    }
}
