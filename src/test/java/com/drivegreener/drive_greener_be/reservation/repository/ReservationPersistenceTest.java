package com.drivegreener.drive_greener_be.reservation.repository;

import com.drivegreener.drive_greener_be.charger.repository.ChargerRepository;
<<<<<<< HEAD
import com.drivegreener.drive_greener_be.charger.exception.ChargerNotFoundException;
import com.drivegreener.drive_greener_be.charger.dto.response.OccupiedIntervalResponse;
import com.drivegreener.drive_greener_be.charger.service.ChargerService;
import com.drivegreener.drive_greener_be.common.exception.InvalidRequestException;
import com.drivegreener.drive_greener_be.reservation.dto.request.CreateReservationRequest;
import com.drivegreener.drive_greener_be.reservation.entity.Reservation;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationConflictException;
import com.drivegreener.drive_greener_be.reservation.exception.ReservationNotFoundException;
import com.drivegreener.drive_greener_be.reservation.service.ReservationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
=======
import com.drivegreener.drive_greener_be.reservation.entity.Reservation;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
>>>>>>> origin/main
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
<<<<<<< HEAD
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
=======
import org.springframework.transaction.annotation.Transactional;
>>>>>>> origin/main
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.SQLException;
<<<<<<< HEAD
import java.time.Clock;
=======
>>>>>>> origin/main
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
<<<<<<< HEAD
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
=======
>>>>>>> origin/main

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Transactional
class ReservationPersistenceTest {
    private static final Instant START = Instant.parse("2026-12-10T09:00:00Z");
    private static final UUID OWNER = UUID.fromString("6d28c47e-8521-4ad5-8dae-23319bc1bb62");
    private static final UUID OTHER_OWNER = UUID.fromString("87f01a82-484e-47f1-bdc9-c833db995715");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private ChargerRepository chargers;

    @Autowired
    private ReservationRepository reservations;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbc;

<<<<<<< HEAD
    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ChargerService chargerService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        @Bean
        @Primary
        Clock reservationTestClock() {
            return Clock.fixed(START.minusSeconds(86400), ZoneOffset.UTC);
        }
    }

    @ParameterizedTest
    @CsvSource({"1, true", "2, false"})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void locksOnlyTheRequestedChargerInIndependentTransactions(long secondChargerId, boolean conflicts) throws Exception {
        var request = new CreateReservationRequest(1L, START, 1);
        var firstWrite = new CountDownLatch(1);
        var allowCommit = new CountDownLatch(1);
        var secondStarted = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var winner = workers.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                var result = reservationService.create(OWNER, request);
                firstWrite.countDown();
                await(allowCommit);
                return result;
            }));
            await(firstWrite);

            var contender = workers.submit(() -> {
                secondStarted.countDown();
                try {
                    reservationService.create(OTHER_OWNER, new CreateReservationRequest(secondChargerId, START, 1));
                    return false;
                } catch (ReservationConflictException expected) {
                    return true;
                }
            });
            await(secondStarted);
            if (conflicts) {
                assertThrows(TimeoutException.class, () -> contender.get(300, TimeUnit.MILLISECONDS));
            } else {
                assertFalse(contender.get(5, TimeUnit.SECONDS));
            }
            allowCommit.countDown();
            assertNotNull(winner.get(10, TimeUnit.SECONDS).id());
            assertEquals(conflicts, contender.get(10, TimeUnit.SECONDS));
            assertEquals(conflicts ? 1 : 2, reservations.count());
        } finally {
            allowCommit.countDown();
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(15, TimeUnit.SECONDS));
            jdbc.update("delete from reservations where owner_id in (?, ?)", OWNER, OTHER_OWNER);
        }
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1800, 3600})
    void rejectsIdenticalPartialAndContainedIntervals(long startOffset) {
        reservationService.create(OWNER, new CreateReservationRequest(1L, START, 2));
        int hours = startOffset == 0 ? 2 : 1;
        assertThrows(ReservationConflictException.class, () -> reservationService.create(
                OTHER_OWNER, new CreateReservationRequest(1L, START.plusSeconds(startOffset), hours)));
    }

    @Test
    void rejectsPastStartsAndUnknownChargers() {
        assertThrows(InvalidRequestException.class, () -> reservationService.create(
                OWNER, new CreateReservationRequest(1L, START.minusSeconds(86401), 1)));
        assertThrows(ChargerNotFoundException.class, () -> reservationService.create(
                OWNER, new CreateReservationRequest(Long.MAX_VALUE, START, 1)));
        assertEquals(0, reservations.count());
    }

    @Test
    void returnsOnlyOverlappingCalendarIntervalsInOrder() {
        Instant next = START.plusSeconds(3600);
        Instant end = next.plusSeconds(3600);
        reservationService.create(OTHER_OWNER, new CreateReservationRequest(1L, next, 1));
        reservationService.create(OWNER, new CreateReservationRequest(1L, START, 1));
        reservationService.create(OWNER, new CreateReservationRequest(2L, START, 1));

        assertEquals(List.of(new OccupiedIntervalResponse(START, next), new OccupiedIntervalResponse(next, end)),
                chargerService.getOccupiedIntervals(1L, START.plusSeconds(1800), next.plusSeconds(1800)));
        assertTrue(chargerService.getOccupiedIntervals(1L, end, end.plusSeconds(3600)).isEmpty());
        assertThrows(InvalidRequestException.class, () -> chargerService.getOccupiedIntervals(1L, end, end));
        assertThrows(ChargerNotFoundException.class,
                () -> chargerService.getOccupiedIntervals(Long.MAX_VALUE, START, end));
    }

    @Test
    void supportsOvernightAdjacentAndParallelChargerBookingsAndReleasesCancelledSlots() {
        Instant late = Instant.parse("2026-12-10T23:30:00Z");
        var request = new CreateReservationRequest(1L, late, 1);
        var overnight = reservationService.create(OWNER, request);
        assertEquals(Instant.parse("2026-12-11T00:30:00Z"), overnight.endTime());
        var adjacent = reservationService.create(OWNER, new CreateReservationRequest(1L, overnight.endTime(), 1));
        var otherCharger = reservationService.create(OTHER_OWNER, new CreateReservationRequest(2L, late, 1));
        assertEquals(late, otherCharger.startTime());
        assertEquals(List.of(overnight, adjacent), reservationService.getOwnReservations(OWNER));
        assertEquals(List.of(otherCharger), reservationService.getOwnReservations(OTHER_OWNER));
        reservationService.cancel(overnight.id(), OWNER);
        var rebooked = reservationService.create(OTHER_OWNER, request);
        assertEquals(late, rebooked.startTime());
    }

    @Test
    void preventsCancellingAnotherOwnersReservation() {
        var booking = reservationService.create(OWNER, new CreateReservationRequest(1L, START, 1));
        assertThrows(ReservationNotFoundException.class, () -> reservationService.cancel(booking.id(), OTHER_OWNER));
        assertEquals(List.of(booking), reservationService.getOwnReservations(OWNER));
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS), "Timed out waiting for the other transaction");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for the other transaction", exception);
        }
    }

=======
>>>>>>> origin/main
    @Test
    void appliesBothMigrationsAndSeedsOnlyChargers() {
        var versions = jdbc.queryForList(
                "select version from flyway_schema_history where success order by installed_rank", String.class);
        assertEquals(List.of("1", "2"), versions);
        var seeded = chargers.findAllByOrderByIdAsc();
        assertEquals(List.of(1L, 2L, 3L), seeded.stream().map(charger -> charger.getId()).toList());
        assertEquals(List.of("Charger 1", "Charger 2", "Charger 3"),
                seeded.stream().map(charger -> charger.getName()).toList());
        assertEquals(0, reservations.count());
    }

    @Test
    void persistsReservationWithChargerAndTimestamps() {
        var charger = chargers.findByIdForUpdate(1L).orElseThrow();
        Instant end = START.plusSeconds(6 * 3600);
        var saved = reservations.saveAndFlush(new Reservation(charger, OWNER, START, end));
        entityManager.clear();

        var reloaded = reservations.findById(saved.getId()).orElseThrow();
        assertEquals(1L, reloaded.getCharger().getId());
        assertEquals("Charger 1", reloaded.getCharger().getName());
        assertEquals(OWNER, reloaded.getOwnerId());
        assertEquals(START, reloaded.getStartTime());
        assertEquals(end, reloaded.getEndTime());
        assertNotNull(reloaded.getCreatedAt());
    }

    @ParameterizedTest
    @ValueSource(longs = {-3600, 0, 1800, 5400, 25200})
    void rejectsInvalidReservationDurations(long seconds) {
        assertInsertFails("23514", 1L, OWNER, START.plusSeconds(seconds));
    }

    @Test
    void enforcesChargerForeignKey() {
        assertInsertFails("23503", Long.MAX_VALUE, OWNER, START.plusSeconds(3600));
    }

    @Test
    void requiresAnOwner() {
        assertInsertFails("23502", 1L, null, START.plusSeconds(3600));
    }

    @Test
    void detectsOverlapsOnlyForTheRequestedChargerAndIgnoresTouchingBounds() {
        var first = save(1L, OWNER, START);
        var second = save(1L, OTHER_OWNER, START.plusSeconds(3600));
        save(2L, OWNER, START);
        Instant overlappingStart = START.plusSeconds(1800);
        Instant overlappingEnd = START.plusSeconds(5400);

        assertTrue(reservations.existsByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThan(
                1L, overlappingEnd, overlappingStart));
        assertEquals(List.of(first.getId(), second.getId()),
                reservations.findAllByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThanOrderByStartTimeAsc(
                        1L, overlappingEnd, overlappingStart).stream().map(Reservation::getId).toList());
        assertFalse(reservations.existsByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThan(
                1L, START, START.minusSeconds(3600)));
        assertFalse(reservations.existsByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThan(
                1L, START.plusSeconds(10800), START.plusSeconds(7200)));
        assertTrue(reservations.findAllByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThanOrderByStartTimeAsc(
                2L, START.plusSeconds(7200), START.plusSeconds(3600)).isEmpty());
    }

    @Test
    void filtersByOwnerAndOrdersByStartTime() {
        var later = save(1L, OWNER, START.plusSeconds(7200));
        var earlier = save(1L, OWNER, START);
        var other = save(1L, OTHER_OWNER, START.plusSeconds(3600));

        assertEquals(List.of(earlier.getId(), later.getId()), reservations.findAllByOwnerIdOrderByStartTimeAscIdAsc(OWNER)
                .stream().map(Reservation::getId).toList());
        assertTrue(reservations.findByIdAndOwnerId(earlier.getId(), OWNER).isPresent());
        assertTrue(reservations.findByIdAndOwnerId(other.getId(), OWNER).isEmpty());
    }

    private Reservation save(Long chargerId, UUID owner, Instant start) {
        return reservations.saveAndFlush(
                new Reservation(chargers.getReferenceById(chargerId), owner, start, start.plusSeconds(3600)));
    }

    private void assertInsertFails(String sqlState, Long chargerId, UUID owner, Instant end) {
        var exception = assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into reservations (charger_id, owner_id, start_time, end_time)
                values (?, ?, ?, ?)
                """, chargerId, owner, START.atOffset(ZoneOffset.UTC), end.atOffset(ZoneOffset.UTC)));
        assertEquals(sqlState, assertInstanceOf(SQLException.class, exception.getMostSpecificCause()).getSQLState());
    }
}
