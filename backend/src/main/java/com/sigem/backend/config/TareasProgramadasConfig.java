package com.sigem.backend.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Habilita las tareas programadas (se pueden apagar con sigem.tareas-programadas.habilitadas=false). */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "sigem.tareas-programadas.habilitadas", havingValue = "true", matchIfMissing = true)
public class TareasProgramadasConfig {
}
