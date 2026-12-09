package com.drivegreener.drive_greener_be.reservation.controller;

import com.drivegreener.drive_greener_be.reservation.dto.request.CreateReservationRequest;
import com.drivegreener.drive_greener_be.reservation.dto.response.ReservationResponse;
import com.drivegreener.drive_greener_be.reservation.service.ReservationOwnerSession;
import com.drivegreener.drive_greener_be.reservation.service.ReservationService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {
    private final ReservationService service;
    private final ReservationOwnerSession owners;

    public ReservationController(ReservationService service, ReservationOwnerSession owners) {
        this.service = service;
        this.owners = owners;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ReservationResponse create(@Valid @RequestBody CreateReservationRequest request, HttpSession session) {
        return service.create(owners.getOrCreateOwner(session), request);
    }

    @GetMapping
    public List<ReservationResponse> getOwnReservations(HttpSession session) {
        return service.getOwnReservations(owners.getOrCreateOwner(session));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable("id") Long id, HttpSession session) {
        service.cancel(id, owners.getOrCreateOwner(session));
    }
}
