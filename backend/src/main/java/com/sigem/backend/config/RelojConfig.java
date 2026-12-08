package com.sigem.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Reloj inyectable: permite fijar la hora en los tests. */
@Configuration
public class RelojConfig {

    /** Zona horaria en la que se interpretan los turnos y los horarios del negocio. */
    public static final ZoneId ZONA_NEGOCIO = ZoneId.of("America/Argentina/Buenos_Aires");

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
