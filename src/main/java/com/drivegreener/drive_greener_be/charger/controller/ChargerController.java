package com.drivegreener.drive_greener_be.charger.controller;

import com.drivegreener.drive_greener_be.charger.dto.response.ChargerResponse;
import com.drivegreener.drive_greener_be.charger.dto.response.OccupiedIntervalResponse;
import com.drivegreener.drive_greener_be.charger.service.ChargerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/chargers")
public class ChargerController {
    private final ChargerService service;

    public ChargerController(ChargerService service) {
        this.service = service;
    }

    @GetMapping
    public List<ChargerResponse> getChargers() {
        return service.getChargers();
    }

    @GetMapping("/{id}/reservations")
    public List<OccupiedIntervalResponse> getOccupiedIntervals(@PathVariable("id") Long id,
            @RequestParam("from") Instant from, @RequestParam("to") Instant to) {
        return service.getOccupiedIntervals(id, from, to);
    }
}
