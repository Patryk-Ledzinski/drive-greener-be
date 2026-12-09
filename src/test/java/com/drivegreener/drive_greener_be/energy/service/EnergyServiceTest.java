package com.drivegreener.drive_greener_be.energy.service;

import com.drivegreener.drive_greener_be.energy.client.CarbonIntensityClient;
import com.drivegreener.drive_greener_be.energy.dto.external.FuelMixDto;
import com.drivegreener.drive_greener_be.energy.dto.external.GenerationIntervalDto;
import com.drivegreener.drive_greener_be.energy.dto.response.ChargingWindowResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class EnergyServiceTest {
    private static final Instant TODAY = Instant.parse("2026-12-09T00:00:00Z");
    private static final Instant TOMORROW = TODAY.plusSeconds(86400);
    private static final Instant END = TODAY.plusSeconds(3 * 86400);

    private final CarbonIntensityClient client = mock(CarbonIntensityClient.class);
    private final EnergyService service = serviceAt(TODAY);

    @Test
    void averagesFuelAndCleanSharesForLondonDatesAndReturnsEmptyDays() {
        Instant londonMidnight = Instant.parse("2026-07-09T23:00:00Z");
        var londonService = serviceAt(londonMidnight.plusSeconds(1800));
        when(client.getGenerationMix(londonMidnight, londonMidnight.plusSeconds(3 * 86400))).thenReturn(List.of(
                interval(londonMidnight, fuel("wind", "40.001"), fuel("biomass", "2"), fuel("gas", "57.999"),
                        fuel("nuclear", "0"), fuel("hydro", "0"), fuel("solar", "0"), fuel("imports", "0"),
                        fuel("coal", "0"), fuel("other", "0")),
                interval(londonMidnight.plusSeconds(1800), fuel("wind", "60.009"), fuel("biomass", "4"),
                        fuel("nuclear", "5"), fuel("hydro", "4"), fuel("solar", "2"), fuel("imports", "24.991"),
                        fuel("gas", "0"), fuel("coal", "0"), fuel("other", "0"))
        ));

        var days = londonService.getDailyMix();

        assertEquals(List.of(LocalDate.parse("2026-07-10"), LocalDate.parse("2026-07-11"),
                LocalDate.parse("2026-07-12")), days.stream().map(day -> day.date()).toList());
        var first = days.getFirst();
        assertEquals(Map.of("wind", new BigDecimal("50.01"), "biomass", new BigDecimal("3.00"),
                "gas", new BigDecimal("29.00"), "nuclear", new BigDecimal("2.50"),
                "hydro", new BigDecimal("2.00"), "solar", new BigDecimal("1.00"),
                "imports", new BigDecimal("12.50"), "coal", new BigDecimal("0.00"),
                "other", new BigDecimal("0.00")), first.energyMix());
        assertEquals(new BigDecimal("58.51"), first.cleanEnergyPercentage());
        assertEquals(2, first.availableIntervals());
        assertEquals(48, first.expectedIntervals());
        assertFalse(first.complete());
        assertEquals(Map.of(), days.getLast().energyMix());
        assertNull(days.getLast().cleanEnergyPercentage());
        assertEquals(0, days.getLast().availableIntervals());
        assertFalse(days.getLast().complete());
    }

    @ParameterizedTest
    @CsvSource({"2026-03-29T00:00:00Z, 46", "2026-10-24T23:00:00Z, 50"})
    void countsActualHalfHoursOnClockChangeDays(String midnight, int count) {
        Instant start = Instant.parse(midnight);
        when(client.getGenerationMix(any(), any())).thenReturn(IntStream.range(0, count)
                .mapToObj(index -> completeInterval(start.plusSeconds(index * 1800L), "80"))
                .toList());

        var day = serviceAt(start).getDailyMix().getFirst();

        assertEquals(count, day.expectedIntervals());
        assertEquals(count, day.availableIntervals());
        assertTrue(day.complete());
    }

    @Test
    void skipsInvalidIntervalsAndCountsTheFirstValidDuplicateOnlyOnce() {
        when(client.getGenerationMix(TODAY, END)).thenReturn(List.of(
                completeInterval(TODAY.minusSeconds(1800), "80"),
                replaceShare(TODAY, "80", new FuelMixDto("wind", new BigDecimal("101"))),
                completeInterval(TODAY, "42"),
                completeInterval(TODAY, "80"),
                new GenerationIntervalDto(TODAY.plusSeconds(1800), TODAY.plusSeconds(2700),
                        completeInterval(TODAY, "80").generationmix()),
                interval(TODAY.plusSeconds(3600)),
                replaceShare(TODAY.plusSeconds(5400), "80", new FuelMixDto("wind", null)),
                replaceShare(TODAY.plusSeconds(7200), "80", fuel("wind", "-1")),
                interval(TODAY.plusSeconds(9000), fuel("wind", "50"), fuel("wind", "40")),
                new GenerationIntervalDto(TODAY.plusSeconds(10800), TODAY.plusSeconds(12600), null),
                completeInterval(TODAY.plusSeconds(12660), "90")
        ));

        var day = service.getDailyMix().getFirst();

        assertEquals(1, day.availableIntervals());
        assertEquals(new BigDecimal("42.00"), day.cleanEnergyPercentage());
    }

    @Test
    void excludesIntervalsMissingEvenAZeroShareFuel() {
        var partialMix = completeInterval(TODAY, "80").generationmix().stream()
                .filter(fuel -> !fuel.fuel().equals("other")).toList();
        when(client.getGenerationMix(TODAY, END)).thenReturn(
                List.of(new GenerationIntervalDto(TODAY, TODAY.plusSeconds(1800), partialMix)));

        var day = service.getDailyMix().getFirst();

        assertEquals(0, day.availableIntervals());
        assertTrue(day.energyMix().isEmpty());
        assertNull(day.cleanEnergyPercentage());
    }

    @ParameterizedTest
    @CsvSource({"18.99, 0", "19, 1", "21, 1", "21.01, 0"})
    void acceptsOnlyTotalsWithinRoundingTolerance(String gas, int expectedAvailable) {
        when(client.getGenerationMix(TODAY, END)).thenReturn(
                List.of(replaceShare(TODAY, "80", fuel("gas", gas))));

        assertEquals(expectedAvailable, service.getDailyMix().getFirst().availableIntervals());
    }

    @Test
    void excludesCleanShareOverOneHundredEvenWithinTotalTolerance() {
        when(client.getGenerationMix(TODAY, END)).thenReturn(
                List.of(replaceShare(TODAY, "100", fuel("wind", "80.25"))));

        var day = service.getDailyMix().getFirst();

        assertEquals(0, day.availableIntervals());
        assertNull(day.cleanEnergyPercentage());
    }

    @Test
    void comparesExactSumsAndReturnsAllTiesInOrderIncludingAnOvernightWindow() {
        Instant late = TOMORROW.plusSeconds(84600);
        Instant nextDay = late.plusSeconds(1800);
        when(client.getGenerationMix(TOMORROW, END)).thenReturn(List.of(
                completeInterval(TOMORROW, "90.001"),
                completeInterval(TOMORROW.plusSeconds(1800), "90.001"),
                completeInterval(late, "90.002"),
                completeInterval(nextDay, "90.0020"),
                completeInterval(nextDay.plusSeconds(1800), "90.002")
        ));

        var result = service.getBestWindows(1);

        assertEquals(1, result.durationHours());
        assertEquals(new BigDecimal("90.00"), result.cleanEnergyPercentage());
        assertEquals(List.of(new ChargingWindowResponse(late, nextDay.plusSeconds(1800)),
                new ChargingWindowResponse(nextDay, nextDay.plusSeconds(3600))), result.windows());
        verify(client).getGenerationMix(TOMORROW, END);
    }

    @Test
    void selectsTheOvernightWindowWithoutBridgingTheForecastGap() {
        Instant late = Instant.parse("2026-12-10T23:30:00Z");
        Instant midnight = Instant.parse("2026-12-11T00:00:00Z");
        when(client.getGenerationMix(TOMORROW, END)).thenReturn(List.of(
                completeInterval(late, "70"),
                completeInterval(midnight, "80"),
                completeInterval(midnight.plusSeconds(3600), "95"),
                completeInterval(midnight.plusSeconds(5400), "40")
        ));

        var result = service.getBestWindows(1);

        assertEquals(List.of(new ChargingWindowResponse(late, midnight.plusSeconds(1800))), result.windows());
        assertEquals(new BigDecimal("75.00"), result.cleanEnergyPercentage());
    }

    @Test
    void doesNotBridgeMissingOrInvalidIntervals() {
        when(client.getGenerationMix(TOMORROW, END)).thenReturn(List.of(
                completeInterval(TOMORROW, "80"),
                replaceShare(TOMORROW.plusSeconds(1800), "80", fuel("wind", "101")),
                completeInterval(TOMORROW.plusSeconds(3600), "80"),
                completeInterval(TOMORROW.plusSeconds(7200), "80")
        ));

        var result = service.getBestWindows(1);

        assertNull(result.cleanEnergyPercentage());
        assertTrue(result.windows().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"11, false", "12, true"})
    void needsTwelveConsecutiveIntervalsForSixHours(int count, boolean found) {
        when(client.getGenerationMix(TOMORROW, END)).thenReturn(IntStream.range(0, count)
                .mapToObj(index -> completeInterval(TOMORROW.plusSeconds(index * 1800L), "75"))
                .toList());

        var result = service.getBestWindows(6);

        assertEquals(found ? List.of(new ChargingWindowResponse(TOMORROW, TOMORROW.plusSeconds(21600)))
                : List.of(), result.windows());
        assertEquals(found ? new BigDecimal("75.00") : null, result.cleanEnergyPercentage());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 7})
    void rejectsUnsupportedHoursBeforeCallingApi(int hours) {
        assertThrows(IllegalArgumentException.class, () -> service.getBestWindows(hours));
        verifyNoInteractions(client);
    }

    private EnergyService serviceAt(Instant instant) {
        return new EnergyService(client, Clock.fixed(instant, ZoneOffset.UTC));
    }

    private static GenerationIntervalDto interval(Instant from, FuelMixDto... fuels) {
        return new GenerationIntervalDto(from, from.plusSeconds(1800), List.of(fuels));
    }

    private static GenerationIntervalDto completeInterval(Instant from, String cleanPercentage) {
        BigDecimal clean = new BigDecimal(cleanPercentage);
        return interval(from, new FuelMixDto("wind", clean.subtract(BigDecimal.valueOf(20))),
                fuel("biomass", "3"), fuel("nuclear", "12"), fuel("hydro", "2"), fuel("solar", "3"),
                new FuelMixDto("gas", BigDecimal.valueOf(100).subtract(clean)),
                fuel("coal", "0"), fuel("imports", "0"), fuel("other", "0"));
    }

    private static GenerationIntervalDto replaceShare(Instant from, String cleanPercentage, FuelMixDto replacement) {
        var mix = completeInterval(from, cleanPercentage).generationmix().stream()
                .map(fuel -> fuel.fuel().equals(replacement.fuel()) ? replacement : fuel)
                .toList();
        return new GenerationIntervalDto(from, from.plusSeconds(1800), mix);
    }

    private static FuelMixDto fuel(String name, String percentage) {
        return new FuelMixDto(name, new BigDecimal(percentage));
    }
}
