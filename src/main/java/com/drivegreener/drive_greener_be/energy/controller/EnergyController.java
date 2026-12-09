package com.drivegreener.drive_greener_be.energy.controller;

import com.drivegreener.drive_greener_be.energy.dto.response.BestChargingWindowsResponse;
import com.drivegreener.drive_greener_be.energy.dto.response.DailyEnergyMixResponse;
import com.drivegreener.drive_greener_be.energy.service.EnergyService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/energy")
public class EnergyController {
    private final EnergyService energyService;

    public EnergyController(EnergyService energyService) {
        this.energyService = energyService;
    }

    @GetMapping("/mix")
    public List<DailyEnergyMixResponse> getDailyMix() {
        return energyService.getDailyMix();
    }

    @GetMapping("/best-window")
    public BestChargingWindowsResponse getBestWindows(@RequestParam("hours") @Min(1) @Max(6) int hours) {
        return energyService.getBestWindows(hours);
    }
}
