package com.drivegreener.drive_greener_be.reservation.dto.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

@JsonIgnoreProperties("ownerId")
public record CreateReservationRequest(
        @NotNull @Positive Long chargerId,
        @NotNull Instant startTime,
        @NotNull @Min(1) @Max(6) Integer durationHours
) {
    @JsonCreator
    public static CreateReservationRequest fromJson(@JsonProperty("chargerId") JsonNode chargerId,
            @JsonProperty("startTime") JsonNode startTime,
            @JsonProperty("durationHours") JsonNode durationHours) {
        if (!isMissing(chargerId) && (!chargerId.isIntegralNumber() || !chargerId.canConvertToLong())) {
            throw new IllegalArgumentException("Charger ID must be an integer.");
        }
        if (!isMissing(startTime) && !startTime.isString()) {
            throw new IllegalArgumentException("Start time must be an ISO-8601 timestamp.");
        }
        if (!isMissing(durationHours) && (!durationHours.isIntegralNumber() || !durationHours.canConvertToInt())) {
            throw new IllegalArgumentException("Duration must be a whole number of hours.");
        }
        return new CreateReservationRequest(isMissing(chargerId) ? null : chargerId.longValue(),
                isMissing(startTime) ? null : Instant.parse(startTime.stringValue()),
                isMissing(durationHours) ? null : durationHours.intValue());
    }

    private static boolean isMissing(JsonNode value) {
        return value == null || value.isNull();
    }
}
