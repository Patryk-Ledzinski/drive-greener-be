package com.drivegreener.drive_greener_be.energy.service;

import com.drivegreener.drive_greener_be.energy.client.CarbonIntensityClient;
import com.drivegreener.drive_greener_be.energy.dto.external.GenerationIntervalDto;
import com.drivegreener.drive_greener_be.energy.dto.response.BestChargingWindowsResponse;
import com.drivegreener.drive_greener_be.energy.dto.response.ChargingWindowResponse;
import com.drivegreener.drive_greener_be.energy.dto.response.DailyEnergyMixResponse;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class EnergyService {
    private static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final long INTERVAL_SECONDS = 1800;
    private static final BigDecimal MAX_PERCENTAGE = BigDecimal.valueOf(100);
    private static final BigDecimal MIN_MIX_TOTAL = BigDecimal.valueOf(99);
    private static final BigDecimal MAX_MIX_TOTAL = BigDecimal.valueOf(101);
    private static final Set<String> CLEAN_FUELS = Set.of("biomass", "nuclear", "hydro", "wind", "solar");
    private static final Set<String> KNOWN_FUELS = Set.of(
            "biomass", "nuclear", "hydro", "wind", "solar", "gas", "coal", "imports", "other");

    private final CarbonIntensityClient client;
    private final Clock clock;

    public EnergyService(CarbonIntensityClient client, Clock clock) {
        this.client = client;
        this.clock = clock;
    }

    public List<DailyEnergyMixResponse> getDailyMix() {
        LocalDate today = LocalDate.now(clock.withZone(LONDON));
        var intervals = loadIntervals(startOfDay(today), startOfDay(today.plusDays(3)));
        var days = new ArrayList<DailyEnergyMixResponse>();
        for (int offset = 0; offset < 3; offset++) {
            LocalDate date = today.plusDays(offset);
            days.add(summarizeDay(date, intervals));
        }
        return List.copyOf(days);
    }

    public BestChargingWindowsResponse getBestWindows(int hours) {
        if (hours < 1 || hours > 6) {
            throw new IllegalArgumentException("Hours must be between 1 and 6");
        }

        LocalDate tomorrow = LocalDate.now(clock.withZone(LONDON)).plusDays(1);
        var intervals = loadIntervals(startOfDay(tomorrow), startOfDay(tomorrow.plusDays(2)));
        int windowSize = hours * 2;
        var window = new ArrayDeque<ValidInterval>(windowSize);
        var bestWindows = new ArrayList<ChargingWindowResponse>();
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal bestSum = null;

        for (ValidInterval interval : intervals) {
            if (!window.isEmpty() && !window.getLast().to().equals(interval.from())) {
                window.clear();
                sum = BigDecimal.ZERO;
            }
            if (window.size() == windowSize) {
                sum = sum.subtract(window.removeFirst().cleanPercentage());
            }
            window.addLast(interval);
            sum = sum.add(interval.cleanPercentage());
            if (window.size() < windowSize) {
                continue;
            }

            int comparison = bestSum == null ? 1 : sum.compareTo(bestSum);
            if (comparison > 0) {
                bestSum = sum;
                bestWindows.clear();
            }
            if (comparison >= 0) {
                bestWindows.add(new ChargingWindowResponse(window.getFirst().from(), interval.to()));
            }
        }

        return new BestChargingWindowsResponse(hours, bestSum == null ? null : average(bestSum, windowSize),
                List.copyOf(bestWindows));
    }

    private DailyEnergyMixResponse summarizeDay(LocalDate date, List<ValidInterval> intervals) {
        Instant from = startOfDay(date);
        Instant to = startOfDay(date.plusDays(1));
        int expected = (int) ((to.getEpochSecond() - from.getEpochSecond()) / INTERVAL_SECONDS);
        var fuelTotals = new LinkedHashMap<String, BigDecimal>();
        BigDecimal cleanTotal = BigDecimal.ZERO;
        int available = 0;

        for (ValidInterval interval : intervals) {
            if (interval.from().isBefore(from) || interval.to().isAfter(to)) {
                continue;
            }
            available++;
            cleanTotal = cleanTotal.add(interval.cleanPercentage());
            interval.fuels().forEach((fuel, percentage) -> fuelTotals.merge(fuel, percentage, BigDecimal::add));
        }

        int intervalCount = available;
        fuelTotals.replaceAll((fuel, total) -> average(total, intervalCount));
        return new DailyEnergyMixResponse(date, Map.copyOf(fuelTotals),
                available == 0 ? null : average(cleanTotal, available), available, expected, available == expected);
    }

    private List<ValidInterval> loadIntervals(Instant from, Instant to) {
        var validIntervals = new ArrayList<ValidInterval>();
        var seenStarts = new HashSet<Instant>();
        for (GenerationIntervalDto interval : client.getGenerationMix(from, to)) {
            if (interval == null || interval.from() == null || interval.to() == null
                    || interval.from().isBefore(from) || interval.to().isAfter(to)
                    || interval.from().getNano() != 0 || interval.from().getEpochSecond() % INTERVAL_SECONDS != 0
                    || !interval.from().plusSeconds(INTERVAL_SECONDS).equals(interval.to())) {
                continue;
            }
            Map<String, BigDecimal> fuels = validateMix(interval);
            if (!fuels.isEmpty()) {
                BigDecimal cleanPercentage = fuels.entrySet().stream()
                        .filter(entry -> CLEAN_FUELS.contains(entry.getKey()))
                        .map(Map.Entry::getValue)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                if (cleanPercentage.compareTo(MAX_PERCENTAGE) <= 0 && seenStarts.add(interval.from())) {
                    validIntervals.add(new ValidInterval(interval.from(), interval.to(), fuels, cleanPercentage));
                }
            }
        }
        return validIntervals;
    }

    private static Map<String, BigDecimal> validateMix(GenerationIntervalDto interval) {
        if (interval.generationmix() == null) {
            return Map.of();
        }
        var fuels = new LinkedHashMap<String, BigDecimal>();
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : interval.generationmix()) {
            if (entry == null || entry.fuel() == null || !KNOWN_FUELS.contains(entry.fuel()) || entry.perc() == null
                    || entry.perc().signum() < 0 || entry.perc().compareTo(MAX_PERCENTAGE) > 0
                    || fuels.putIfAbsent(entry.fuel(), entry.perc()) != null) {
                return Map.of();
            }
            total = total.add(entry.perc());
        }
        if (fuels.size() != KNOWN_FUELS.size()
                || total.compareTo(MIN_MIX_TOTAL) < 0 || total.compareTo(MAX_MIX_TOTAL) > 0) {
            return Map.of();
        }
        return fuels;
    }

    private static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(LONDON).toInstant();
    }

    private static BigDecimal average(BigDecimal sum, int count) {
        return sum.divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    private record ValidInterval(Instant from, Instant to, Map<String, BigDecimal> fuels, BigDecimal cleanPercentage) {}
}
