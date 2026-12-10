package com.drivegreener.drive_greener_be.reservation.controller;

import com.drivegreener.drive_greener_be.charger.dto.response.ChargerResponse;
import com.drivegreener.drive_greener_be.charger.dto.response.OccupiedIntervalResponse;
import com.drivegreener.drive_greener_be.charger.exception.ChargerNotFoundException;
import com.drivegreener.drive_greener_be.charger.service.ChargerService;
import com.drivegreener.drive_greener_be.common.exception.InvalidRequestException;
import com.drivegreener.drive_greener_be.reservation.dto.request.CreateReservationRequest;
import com.drivegreener.drive_greener_be.reservation.dto.response.ReservationResponse;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationConflictException;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationNotFoundException;
import com.drivegreener.drive_greener_be.reservation.service.ReservationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "app.frontend-url=http://localhost:5173"
})
class ReservationApiTest {
    private static final String RESERVATIONS = "/api/reservations";
    private static final String CSRF_HEADER = "X-Drive-Greener-CSRF";
    private static final String FRONTEND = "http://localhost:5173";
    private static final String UNTRUSTED_ORIGIN = "https://untrusted.example";
    private static final Instant START = Instant.parse("2026-12-10T12:00:00Z");
    private static final Instant END = START.plusSeconds(3600);
    private static final String JSON = """
            {"chargerId":1,"startTime":"2026-12-10T12:00:00Z","durationHours":%s}
            """;

    @Autowired
    private WebApplicationContext context;
    @MockitoBean
    private ReservationService reservations;
    @MockitoBean
    private ChargerService chargers;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 6})
    void createsReservationsWithSupportedDurations(int hours) throws Exception {
        when(reservations.create(any(), any())).thenAnswer(invocation -> {
            CreateReservationRequest request = invocation.getArgument(1);
            return new ReservationResponse(7L, request.chargerId(), "Charger 1", request.startTime(),
                    request.startTime().plusSeconds(request.durationHours() * 3600L), request.durationHours());
        });

        mvc.perform(post(RESERVATIONS).contentType(MediaType.APPLICATION_JSON).content(JSON.formatted(hours))
                        .header(CSRF_HEADER, "1").header(HttpHeaders.ORIGIN, FRONTEND))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, allOf(containsString("no-store"), containsString("private"))))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.chargerId").value(1))
                .andExpect(jsonPath("$.chargerName").value("Charger 1"))
                .andExpect(jsonPath("$.startTime").value(START.toString()))
                .andExpect(jsonPath("$.endTime").value(START.plusSeconds(hours * 3600L).toString()))
                .andExpect(jsonPath("$.durationHours").value(hours))
                .andExpect(jsonPath("$.ownerId").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "7", "1.5", "1.0", "1e0", "\"1\"", "true", "2147483648", "null"})
    void rejectsInvalidDurationsWithoutCallingTheService(String duration) throws Exception {
        assertInvalidBody(JSON.formatted(duration));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "{}", "{\"chargerId\":1}", "{\"startTime\":\"2026-12-10T12:00:00Z\",\"durationHours\":1}",
            "{\"chargerId\":1,\"startTime\":\"2026-12-10T12:00:00Z\"}",
            "{\"chargerId\":1,\"startTime\":\"tomorrow\",\"durationHours\":1}",
            "{\"chargerId\":1,\"startTime\":123,\"durationHours\":1}",
            "{\"chargerId\":\"1\",\"startTime\":\"2026-12-10T12:00:00Z\",\"durationHours\":1}"})
    void rejectsMissingFieldsAndMalformedValues(String body) throws Exception {
        assertInvalidBody(body);
    }

    @Test
    void mapsMissingChargerInvalidTimeAndConflictToTheirHttpStatuses() throws Exception {
        when(reservations.create(any(), any())).thenThrow(new ChargerNotFoundException())
                .thenThrow(new InvalidRequestException("Start time must not be in the past."))
                .thenThrow(new ReservationConflictException());

        for (int expected : List.of(404, 400, 409)) {
            mvc.perform(post(RESERVATIONS).contentType(MediaType.APPLICATION_JSON).content(JSON.formatted(1))
                            .header(CSRF_HEADER, "1"))
                    .andExpect(status().is(expected)).andExpect(jsonPath("$.status").value(expected));
        }
    }

    @Test
    void scopesCreationListingAndCancellationToTheCurrentSession() throws Exception {
        var reservation = new ReservationResponse(7L, 1L, "Charger 1", START, END, 1);
        var firstSession = new MockHttpSession();
        var secondSession = new MockHttpSession();
        var suppliedOwner = UUID.fromString("6d28c47e-8521-4ad5-8dae-23319bc1bb62");
        when(reservations.create(any(), any())).thenReturn(reservation);
        String body = JSON.formatted(1).strip().replace("}", ",\"ownerId\":\"" + suppliedOwner + "\"}");

        mvc.perform(post(RESERVATIONS).session(firstSession).contentType(MediaType.APPLICATION_JSON)
                        .content(body).header(CSRF_HEADER, "1"))
                .andExpect(status().isCreated());

        var owner = ArgumentCaptor.forClass(UUID.class);
        verify(reservations).create(owner.capture(), any());
        assertNotEquals(suppliedOwner, owner.getValue());
        when(reservations.getOwnReservations(owner.getValue())).thenReturn(List.of(reservation));
        mvc.perform(get(RESERVATIONS).session(firstSession))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, allOf(containsString("no-store"), containsString("private"))))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].ownerId").doesNotHaveJsonPath());
        mvc.perform(get(RESERVATIONS).session(secondSession).param("ownerId", owner.getValue().toString()))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        var reads = ArgumentCaptor.forClass(UUID.class);
        verify(reservations, times(2)).getOwnReservations(reads.capture());
        assertEquals(owner.getValue(), reads.getAllValues().getFirst());
        assertNotEquals(owner.getValue(), reads.getAllValues().getLast());

        doThrow(new ReservationNotFoundException()).when(reservations).cancel(eq(7L), any());
        doNothing().when(reservations).cancel(7L, owner.getValue());
        mvc.perform(delete(RESERVATIONS + "/7").session(secondSession).header(CSRF_HEADER, "1"))
                .andExpect(status().isNotFound());
        mvc.perform(delete(RESERVATIONS + "/7").session(firstSession).header(CSRF_HEADER, "1"))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, allOf(containsString("no-store"), containsString("private"))))
                .andExpect(content().string(""));
        verify(reservations).cancel(7L, owner.getValue());
    }

    @Test
    void listsChargersAndReturnsOnlyCalendarTimestamps() throws Exception {
        when(chargers.getChargers()).thenReturn(List.of(new ChargerResponse(1L, "Charger 1")));
        when(chargers.getOccupiedIntervals(1L, START, END))
                .thenReturn(List.of(new OccupiedIntervalResponse(START, END)));
        when(chargers.getOccupiedIntervals(2L, START, END)).thenThrow(new ChargerNotFoundException());
        when(chargers.getOccupiedIntervals(1L, END, START)).thenThrow(new InvalidRequestException("Invalid range."));

        mvc.perform(get("/api/chargers"))
                .andExpect(status().isOk()).andExpect(content().json("""
                        [{"id":1,"name":"Charger 1"}]
                        """));
        mvc.perform(get("/api/chargers/1/reservations").param("from", START.toString()).param("to", END.toString()))
                .andExpect(status().isOk()).andExpect(content().json("""
                        [{"startTime":"2026-12-10T12:00:00Z","endTime":"2026-12-10T13:00:00Z"}]
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        mvc.perform(get("/api/chargers/2/reservations").param("from", START.toString()).param("to", END.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/chargers/1/reservations").param("from", END.toString()).param("to", START.toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/chargers/1/reservations").param("from", "not-a-date").param("to", END.toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/chargers/1/reservations").param("to", END.toString()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/chargers/invalid/reservations").param("from", START.toString()).param("to", END.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void allowsTrustedPreflightAndRejectsCrossOriginOrUnmarkedWrites() throws Exception {
        mvc.perform(options(RESERVATIONS + "/7").header(HttpHeaders.ORIGIN, FRONTEND)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, CSRF_HEADER))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONTEND))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"))
                .andExpect(header().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS));
        mvc.perform(options(RESERVATIONS + "/7").header(HttpHeaders.ORIGIN, UNTRUSTED_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(RESERVATIONS + "/7").header(HttpHeaders.ORIGIN, UNTRUSTED_ORIGIN).header(CSRF_HEADER, "1"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(RESERVATIONS + "/7").header(HttpHeaders.ORIGIN, FRONTEND))
                .andExpect(status().isForbidden());
        mvc.perform(post(RESERVATIONS).contentType(MediaType.APPLICATION_JSON).content(JSON.formatted(1)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reservations);
    }

    private void assertInvalidBody(String body) throws Exception {
        mvc.perform(post(RESERVATIONS).contentType(MediaType.APPLICATION_JSON).content(body).header(CSRF_HEADER, "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.trace").doesNotHaveJsonPath());
        verifyNoInteractions(reservations);
    }
}
