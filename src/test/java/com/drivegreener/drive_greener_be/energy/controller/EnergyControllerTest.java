package com.drivegreener.drive_greener_be.energy.controller;

import com.drivegreener.drive_greener_be.energy.client.CarbonIntensityClient;
import com.drivegreener.drive_greener_be.energy.dto.external.FuelMixDto;
import com.drivegreener.drive_greener_be.energy.dto.external.GenerationIntervalDto;
import com.drivegreener.drive_greener_be.energy.exception.CarbonIntensityApiException;
import com.drivegreener.drive_greener_be.energy.service.EnergyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EnergyControllerTest {
    private static final Instant TODAY = Instant.parse("2026-12-09T00:00:00Z");
    private static final Instant TOMORROW = TODAY.plusSeconds(86400);
    private static final Instant END = TODAY.plusSeconds(3 * 86400);

    private final CarbonIntensityClient client = mock(CarbonIntensityClient.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var service = new EnergyService(client, Clock.fixed(TODAY, ZoneOffset.UTC));
        mvc = MockMvcBuilders.standaloneSetup(new EnergyController(service))
                .setControllerAdvice(new EnergyExceptionHandler())
                .build();
    }

    @Test
    void servesDailyMixIncludingEmptyDays() throws Exception {
        when(client.getGenerationMix(TODAY, END)).thenReturn(List.of(interval(TODAY, "80")));

        mvc.perform(get("/api/energy/mix"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].date").value("2026-12-09"))
                .andExpect(jsonPath("$[0].energyMix.wind").value(60))
                .andExpect(jsonPath("$[0].energyMix.gas").value(20))
                .andExpect(jsonPath("$[0].cleanEnergyPercentage").value(80))
                .andExpect(jsonPath("$[0].availableIntervals").value(1))
                .andExpect(jsonPath("$[0].expectedIntervals").value(48))
                .andExpect(jsonPath("$[0].complete").value(false))
                .andExpect(jsonPath("$[1].energyMix").isEmpty())
                .andExpect(jsonPath("$[1].cleanEnergyPercentage").value(nullValue()));
    }

    @Test
    void servesBestChargingWindow() throws Exception {
        when(client.getGenerationMix(TOMORROW, END)).thenReturn(List.of(
                interval(TOMORROW, "80"), interval(TOMORROW.plusSeconds(1800), "95")));

        mvc.perform(get("/api/energy/best-window").param("hours", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.durationHours").value(1))
                .andExpect(jsonPath("$.cleanEnergyPercentage").value(87.5))
                .andExpect(jsonPath("$.windows.length()").value(1))
                .andExpect(jsonPath("$.windows[0].from").value("2026-12-10T00:00:00Z"))
                .andExpect(jsonPath("$.windows[0].to").value("2026-12-10T01:00:00Z"));
    }

    @Test
    void servesEmptyWindowsOnAnEmptyForecast() throws Exception {
        when(client.getGenerationMix(TOMORROW, END)).thenReturn(List.of());

        mvc.perform(get("/api/energy/best-window").param("hours", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windows").isEmpty())
                .andExpect(jsonPath("$.cleanEnergyPercentage").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "7", "2.5", "invalid", ""})
    void returnsBadRequestForInvalidHours(String hours) throws Exception {
        mvc.perform(get("/api/energy/best-window").param("hours", hours))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Hours must be an integer between 1 and 6."));
        verifyNoInteractions(client);
    }

    @Test
    void returnsBadRequestForMissingHours() throws Exception {
        mvc.perform(get("/api/energy/best-window"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/energy/mix", "/api/energy/best-window"})
    void returnsServiceUnavailableWithoutLeakingUpstreamDetails(String path) throws Exception {
        when(client.getGenerationMix(any(), any()))
                .thenThrow(new CarbonIntensityApiException("Internal upstream details"));

        mvc.perform(get(path).param("hours", "1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("Energy forecast is unavailable."))
                .andExpect(content().string(not(containsString("Internal upstream details"))));
    }

    private static GenerationIntervalDto interval(Instant from, String cleanPercentage) {
        BigDecimal clean = new BigDecimal(cleanPercentage);
        return new GenerationIntervalDto(from, from.plusSeconds(1800), List.of(
                new FuelMixDto("wind", clean.subtract(BigDecimal.valueOf(20))),
                new FuelMixDto("biomass", BigDecimal.valueOf(3)),
                new FuelMixDto("nuclear", BigDecimal.valueOf(12)),
                new FuelMixDto("hydro", BigDecimal.valueOf(2)),
                new FuelMixDto("solar", BigDecimal.valueOf(3)),
                new FuelMixDto("gas", BigDecimal.valueOf(100).subtract(clean)),
                new FuelMixDto("coal", BigDecimal.ZERO),
                new FuelMixDto("imports", BigDecimal.ZERO),
                new FuelMixDto("other", BigDecimal.ZERO)
        ));
    }
}
