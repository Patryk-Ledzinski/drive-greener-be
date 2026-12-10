package com.drivegreener.drive_greener_be.reservation.exception;

public class ReservationConflictException extends RuntimeException {
    public ReservationConflictException() {
        super("The charger is already booked for part of this time.");
    }
}
