package com.drivegreener.drive_greener_be.energy.client;

import com.drivegreener.drive_greener_be.energy.dto.external.FuelMixDto;
import com.drivegreener.drive_greener_be.energy.dto.external.GenerationIntervalDto;
import com.drivegreener.drive_greener_be.energy.exception.CarbonIntensityApiException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CarbonIntensityClientTest {
    private static final Instant FROM = Instant.parse("2026-12-09T12:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-09T13:30:00Z");
    private static final String FIRST_INTERVAL = """
            {"from":"2026-12-09T12:00Z","to":"2026-12-09T12:30Z",
             "generationmix":[{"fuel":"wind","perc":41.25}]}
            """;

    private HttpServer server;
    private CarbonIntensityClient client;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        client = new CarbonIntensityClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void requestsUtcMinuteTimestampsAndMapsJson() {
        var request = new AtomicReference<Request>();
        respond(200, "{\"data\":[" + FIRST_INTERVAL + "]}", request);

        var result = client.getGenerationMix(FROM, FROM.plusSeconds(1800));

        assertEquals(new Request("GET", "/generation/2026-12-09T12:00Z/2026-12-09T12:30Z",
                "application/json"), request.get());
        assertEquals(List.of(new GenerationIntervalDto(FROM, FROM.plusSeconds(1800),
                List.of(new FuelMixDto("wind", new BigDecimal("41.25"))))), result);
    }

    @Test
    void returnsAnEmptyListForAnEmptyDataArray() {
        respond(200, """
                {"data":[]}
                """);

        assertTrue(client.getGenerationMix(FROM, TO).isEmpty());
    }

    @Test
    void returnsOnlyAvailableIntervalsWhenOneIsMissing() {
        respond(200, """
                {"data":[%s,
                  {"from":"2026-12-09T13:00Z","to":"2026-12-09T13:30Z","generationmix":[]}
                ]}
                """.formatted(FIRST_INTERVAL));

        assertEquals(List.of(FROM, Instant.parse("2026-12-09T13:00:00Z")),
                client.getGenerationMix(FROM, TO).stream().map(GenerationIntervalDto::from).toList());
    }

    @Test
    void filtersOutOfRangeIntervalsAndSortsTheRemainingForecast() {
        respond(200, """
                {"data":[
                  {"from":"2026-12-09T00:30Z","to":"2026-12-09T01:00Z","generationmix":[]},
                  {"from":"2026-12-08T23:30Z","to":"2026-12-09T00:00Z","generationmix":[]},
                  {"from":"2026-12-09T02:00Z","to":"2026-12-09T02:30Z","generationmix":[]},
                  {"from":"2026-12-09T00:00Z","to":"2026-12-09T00:30Z","generationmix":[]},
                  {"from":"2026-12-09T01:15Z","to":"2026-12-09T01:45Z","generationmix":[]}
                ]}
                """);

        var midnight = Instant.parse("2026-12-09T00:00:00Z");
        var result = client.getGenerationMix(midnight, midnight.plusSeconds(5400));

        assertEquals(List.of(midnight, midnight.plusSeconds(1800)),
                result.stream().map(GenerationIntervalDto::from).toList());
    }

    @Test
    void reportsHttpErrors() {
        respond(503, "{}");

        var exception = assertThrows(CarbonIntensityApiException.class,
                () -> client.getGenerationMix(FROM, TO));
        assertTrue(exception.getMessage().contains("503"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "{}", "{\"data\":null}", "{\"data\":{}}",
            "{\"data\":[{\"from\":\"invalid\"}]}"})
    void rejectsInvalidResponses(String response) {
        respond(200, response);

        assertThrows(CarbonIntensityApiException.class, () -> client.getGenerationMix(FROM, TO));
    }

    @Test
    void preservesUsableIntervalsWhenAnotherEntryHasMissingFields() {
        respond(200, """
                {"data":[null, {"from":"2026-12-09T12:30Z"},
                  {"from":"2026-12-09T13:00Z","to":"2026-12-09T13:30Z","generationmix":null},
                  %s
                ]}
                """.formatted(FIRST_INTERVAL));

        assertEquals(List.of(FROM, Instant.parse("2026-12-09T13:00:00Z")),
                client.getGenerationMix(FROM, TO).stream().map(GenerationIntervalDto::from).toList());
    }

    @Test
    void reportsCommunicationFailure() {
        server.createContext("/generation", exchange -> exchange.close());

        var exception = assertThrows(CarbonIntensityApiException.class,
                () -> client.getGenerationMix(FROM, TO));
        assertEquals("Could not reach Carbon Intensity API", exception.getMessage());
    }

    private void respond(int status, String body) {
        respond(status, body, new AtomicReference<>());
    }

    private void respond(int status, String body, AtomicReference<Request> request) {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        server.createContext("/generation", exchange -> {
            try (exchange) {
                request.set(new Request(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                        exchange.getRequestHeaders().getFirst("Accept")));
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, response.length);
                exchange.getResponseBody().write(response);
            }
        });
    }

    private record Request(String method, String path, String accept) {}
}
