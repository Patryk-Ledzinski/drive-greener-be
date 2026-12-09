package com.drivegreener.drive_greener_be.energy;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
class EnergyConfiguration {
    @Bean
    Clock energyClock() {
        return Clock.systemUTC();
    }
}
