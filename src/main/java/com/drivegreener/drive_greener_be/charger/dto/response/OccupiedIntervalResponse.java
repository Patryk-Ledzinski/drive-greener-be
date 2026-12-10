package com.drivegreener.drive_greener_be.charger.dto.response;

import java.time.Instant;

public record OccupiedIntervalResponse(Instant startTime, Instant endTime) {}
