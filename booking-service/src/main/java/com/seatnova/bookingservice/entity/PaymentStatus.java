package com.seatnova.bookingservice.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;


public enum PaymentStatus {
    SUCCESSFUL,
    PENDING,
    FAILED,
    ABORTED,
    REFUND_PENDING,
    REFUNDED,
    REFUND_FAILED

}