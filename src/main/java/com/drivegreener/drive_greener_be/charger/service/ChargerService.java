package com.drivegreener.drive_greener_be.charger.service;

import com.drivegreener.drive_greener_be.charger.dto.response.ChargerResponse;
import com.drivegreener.drive_greener_be.charger.dto.response.OccupiedIntervalResponse;
import com.drivegreener.drive_greener_be.charger.exception.ChargerNotFoundException;
import com.drivegreener.drive_greener_be.charger.repository.ChargerRepository;
import com.drivegreener.drive_greener_be.common.exception.InvalidRequestException;
import com.drivegreener.drive_greener_be.reservation.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ChargerService {
    private final ChargerRepository chargers;
    private final ReservationRepository reservations;

    public ChargerService(ChargerRepository chargers, ReservationRepository reservations) {
        this.chargers = chargers;
        this.reservations = reservations;
    }

    public List<ChargerResponse> getChargers() {
        return chargers.findAllByOrderByIdAsc().stream()
                .map(charger -> new ChargerResponse(charger.getId(), charger.getName()))
                .toList();
    }

    public List<OccupiedIntervalResponse> getOccupiedIntervals(Long chargerId, Instant from, Instant to) {
        if (!from.isBefore(to)) {
            throw new InvalidRequestException("The from time must be earlier than the to time.");
        }
        if (!chargers.existsById(chargerId)) {
            throw new ChargerNotFoundException();
        }
        return reservations.findAllByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThanOrderByStartTimeAsc(
                        chargerId, to, from).stream()
                .map(reservation -> new OccupiedIntervalResponse(reservation.getStartTime(), reservation.getEndTime()))
                .toList();
    }
}
