package com.drivegreener.drive_greener_be.common.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {
    @GetMapping("/api/health")
    ResponseEntity<Void> health() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).build();
    }
}
