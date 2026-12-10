package com.drivegreener.drive_greener_be.reservation.dto.response;

import java.time.Instant;

public record ReservationResponse(
        Long id, Long chargerId, String chargerName, Instant startTime, Instant endTime, long durationHours
) {}
