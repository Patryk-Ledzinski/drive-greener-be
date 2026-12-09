package com.drivegreener.drive_greener_be.reservation.repository;

import com.drivegreener.drive_greener_be.reservation.entity.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    boolean existsByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThan(
            Long chargerId, Instant requestedEnd, Instant requestedStart);

    List<Reservation> findAllByOwnerIdOrderByStartTimeAscIdAsc(UUID ownerId);

    Optional<Reservation> findByIdAndOwnerId(Long id, UUID ownerId);

    List<Reservation> findAllByCharger_IdAndStartTimeLessThanAndEndTimeGreaterThanOrderByStartTimeAsc(
            Long chargerId, Instant requestedEnd, Instant requestedStart);
}
