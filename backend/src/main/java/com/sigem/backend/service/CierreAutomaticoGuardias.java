package com.sigem.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Cada minuto finaliza las guardias cuyo turno terminó (ver GuardiaService#cerrarGuardiasVencidas). */
@Component
public class CierreAutomaticoGuardias {

    private static final Logger log = LoggerFactory.getLogger(CierreAutomaticoGuardias.class);

    private final GuardiaService guardiaService;

    public CierreAutomaticoGuardias(GuardiaService guardiaService) {
        this.guardiaService = guardiaService;
    }

    @Scheduled(fixedDelayString = "${sigem.guardias.cierre-automatico-ms:60000}", initialDelay = 30000)
    public void ejecutar() {
        try {
            guardiaService.cerrarGuardiasVencidas();
        } catch (RuntimeException e) {
            log.error("Falló el cierre automático de guardias", e);
        }
    }
}
