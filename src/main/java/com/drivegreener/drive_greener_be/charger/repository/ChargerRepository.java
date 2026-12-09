package com.drivegreener.drive_greener_be.charger.repository;

import com.drivegreener.drive_greener_be.charger.entity.Charger;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChargerRepository extends JpaRepository<Charger, Long> {
    List<Charger> findAllByOrderByIdAsc();

    // The calling transaction must hold the lock through the reservation write.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select charger from Charger charger where charger.id = :id")
    Optional<Charger> findByIdForUpdate(@Param("id") Long id);
}
