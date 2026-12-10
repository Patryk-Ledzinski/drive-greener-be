package com.drivegreener.drive_greener_be.charger.exception;

public class ChargerNotFoundException extends RuntimeException {
    public ChargerNotFoundException() {
        super("Charger not found.");
    }
}
