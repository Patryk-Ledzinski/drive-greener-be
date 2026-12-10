package com.drivegreener.drive_greener_be.reservation.exception;

public class ReservationNotFoundException extends RuntimeException {
    public ReservationNotFoundException() {
        super("Reservation not found.");
    }
}
