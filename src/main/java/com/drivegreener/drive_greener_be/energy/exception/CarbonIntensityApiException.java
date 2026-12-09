package com.drivegreener.drive_greener_be.energy.exception;

public class CarbonIntensityApiException extends RuntimeException {
    public CarbonIntensityApiException(String message) {
        super(message);
    }

    public CarbonIntensityApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
