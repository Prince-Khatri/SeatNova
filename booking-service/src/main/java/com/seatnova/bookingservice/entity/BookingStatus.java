package com.seatnova.bookingservice.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;


public enum BookingStatus {
    HOLD,
    CONFIRMED,
    CANCELLATION_PENDING,
    CANCELLED,
    EXPIRED,
    REFUND_FAILED
}