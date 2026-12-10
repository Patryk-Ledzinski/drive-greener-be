package com.drivegreener.drive_greener_be.reservation.service;

import com.drivegreener.drive_greener_be.charger.exception.ChargerNotFoundException;
import com.drivegreener.drive_greener_be.charger.repository.ChargerRepository;
import com.drivegreener.drive_greener_be.common.exception.InvalidRequestException;
import com.drivegreener.drive_greener_be.reservation.dto.request.CreateReservationRequest;
import com.drivegreener.drive_greener_be.reservation.dto.response.ReservationResponse;
import com.drivegreener.drive_greener_be.reservation.entity.Reservation;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationConflictException;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationNotFoundException;
import com.drivegreener.drive_greener_be.reservation.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class ReservationService {
    private final ChargerRepository chargers;
    private final ReservationRepository reservations;
    private final Clock clock;

    public ReservationService(ChargerRepository chargers, ReservationRepository reservations, Clock clock) {
        this.chargers = chargers;
        this.reservations = reservations;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservationResponse create(UUID ownerId, CreateReservationRequest request) {
        var charger = chargers.findByIdForUpdate(request.chargerId()).orElseThrow(ChargerNotFoundException::new);
        Instant requestedStart = request.startTime();
        if (requestedStart.isBefore(clock.instant())) {
            throw new InvalidRequestException("Start time must not be in the past.");
        }
        // Keep the database comparison, inserted interval and response on the same microsecond boundary.
        Instant start = requestedStart.truncatedTo(ChronoUnit.MICROS);
        if (start.isBefore(requestedStart)) {
            start = start.plus(1, ChronoUnit.MICROS);
        }
        Instant end = start.plus(request.durationHours(), ChronoUnit.HOURS);
        if (reservations.existsByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThan(charger.getId(), end, start)) {
            throw new ReservationConflictException();
        }

        return toResponse(reservations.save(new Reservation(charger, ownerId, start, end)));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> getOwnReservations(UUID ownerId) {
        return reservations.findAllByOwnerIdOrderByStartTimeAscIdAsc(ownerId).stream()
                .map(ReservationService::toResponse)
                .toList();
    }

    @Transactional
    public void cancel(Long id, UUID ownerId) {
        var reservation = reservations.findByIdAndOwnerId(id, ownerId).orElseThrow(ReservationNotFoundException::new);
        reservations.delete(reservation);
    }

    private static ReservationResponse toResponse(Reservation reservation) {
        var charger = reservation.getCharger();
        return new ReservationResponse(reservation.getId(), charger.getId(), charger.getName(),
                reservation.getStartTime(), reservation.getEndTime(),
                Duration.between(reservation.getStartTime(), reservation.getEndTime()).toHours());
    }
}
