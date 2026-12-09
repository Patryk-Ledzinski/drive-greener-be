package com.drivegreener.drive_greener_be.energy.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

public record DailyEnergyMixResponse(
        LocalDate date,
        Map<String, BigDecimal> energyMix,
        BigDecimal cleanEnergyPercentage,
        int availableIntervals,
        int expectedIntervals,
        boolean complete
) {}
