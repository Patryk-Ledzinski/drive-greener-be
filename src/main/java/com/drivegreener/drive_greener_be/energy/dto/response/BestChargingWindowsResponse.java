package com.drivegreener.drive_greener_be.energy.dto.response;

import java.math.BigDecimal;
import java.util.List;

public record BestChargingWindowsResponse(
        int durationHours,
        BigDecimal cleanEnergyPercentage,
        List<ChargingWindowResponse> windows
) {}
