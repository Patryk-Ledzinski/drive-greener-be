package com.drivegreener.drive_greener_be.common.controller;

import com.drivegreener.drive_greener_be.charger.controller.ChargerController;
import com.drivegreener.drive_greener_be.charger.exception.ChargerNotFoundException;
import com.drivegreener.drive_greener_be.common.exception.InvalidRequestException;
import com.drivegreener.drive_greener_be.reservation.controller.ReservationController;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationConflictException;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = {ChargerController.class, ReservationController.class})
class ReservationApiExceptionHandler {
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class})
    ProblemDetail handleInvalidBody() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Provide a positive chargerId, an ISO-8601 startTime and an integer durationHours between 1 and 6.");
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class})
    ProblemDetail handleInvalidParameters() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Check the identifier and provide any required times in ISO-8601 format.");
    }

    @ExceptionHandler(InvalidRequestException.class)
    ProblemDetail handleInvalidRequest(InvalidRequestException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler({ChargerNotFoundException.class, ReservationNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ReservationConflictException.class)
    ProblemDetail handleConflict(ReservationConflictException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail handleRejectedRequest(ResponseStatusException exception) {
        return exception.getBody();
    }
}
