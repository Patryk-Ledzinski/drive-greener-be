package com.drivegreener.drive_greener_be.energy.controller;

import com.drivegreener.drive_greener_be.energy.exception.CarbonIntensityApiException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(assignableTypes = EnergyController.class)
class EnergyExceptionHandler {
    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HandlerMethodValidationException.class
    })
    ProblemDetail handleInvalidHours() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Hours must be an integer between 1 and 6.");
    }

    @ExceptionHandler(CarbonIntensityApiException.class)
    ProblemDetail handleUnavailableForecast() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Energy forecast is unavailable.");
    }
}
