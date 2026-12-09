package com.drivegreener.drive_greener_be.energy.dto.external;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.List;

public record GenerationIntervalDto(
        @JsonFormat(pattern = "uuuu-MM-dd'T'HH:mm[:ss]XXX") Instant from,
        @JsonFormat(pattern = "uuuu-MM-dd'T'HH:mm[:ss]XXX") Instant to,
        List<FuelMixDto> generationmix
) {}
