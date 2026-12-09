package com.drivegreener.drive_greener_be.energy.dto.response;

import java.time.Instant;

public record ChargingWindowResponse(Instant from, Instant to) {}
