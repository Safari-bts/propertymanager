package com.brightsafari.propertymanager.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** "Today" is East Africa Time, wherever the server runs. Tests can replace this bean with a fixed clock. */
@Configuration
public class ClockConfig {

    public static final ZoneId EAT = ZoneId.of("Africa/Dar_es_Salaam");

    @Bean
    public Clock clock() {
        return Clock.system(EAT);
    }
}
