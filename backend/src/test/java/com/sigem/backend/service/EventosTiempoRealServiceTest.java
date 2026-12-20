package com.sigem.backend.service;

import com.sigem.backend.config.EventosDeCambiosInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Canal de tiempo real (SSE): conexiones por usuario y aviso de "datos actualizados". */
class EventosTiempoRealServiceTest {

    private EventosTiempoRealService eventos;

    @BeforeEach
    void setUp() {
        eventos = new EventosTiempoRealService();
    }

    @Test
    void cadaSesionAbiertaQuedaRegistradaPorSeparado() {
        SseEmitter navegador = eventos.suscribir("despacho");
        SseEmitter incognito = eventos.suscribir("despacho");
        eventos.suscribir("fcastro");

        assertNotNull(navegador);
        assertNotNull(incognito);
        assertEquals(2, eventos.conexionesDe("despacho"));
        assertEquals(1, eventos.conexionesDe("fcastro"));
        assertEquals(3, eventos.conexionesTotales());
    }

    @Test
    void unaConexionCerradaSeDejaDeContar() {
        SseEmitter navegador = eventos.suscribir("despacho");
        eventos.suscribir("despacho");

        eventos.quitar("despacho", navegador);

        assertEquals(1, eventos.conexionesDe("despacho"));
    }

    @Test
    void avisarDatosActualizadosNoFallaSinConexiones() {
        eventos.datosActualizados("incidentes");
        assertEquals(0, eventos.conexionesTotales());
    }

    @Test
    void elRecursoSeTomaDelPrimerTramoDeLaRutaDeLaApi() {
        assertEquals(Optional.of("incidentes"), EventosDeCambiosInterceptor.recursoDe("/api/incidentes/12/reasignar"));
        assertEquals(Optional.of("guardias"), EventosDeCambiosInterceptor.recursoDe("/api/guardias"));
        assertEquals(Optional.of("deposito-central"), EventosDeCambiosInterceptor.recursoDe("/api/deposito-central/ingresos"));
        // Lo que no cambia datos compartidos no se anuncia.
        assertEquals(Optional.empty(), EventosDeCambiosInterceptor.recursoDe("/api/auth/login"));
        assertEquals(Optional.empty(), EventosDeCambiosInterceptor.recursoDe("/api/eventos"));
        assertEquals(Optional.empty(), EventosDeCambiosInterceptor.recursoDe("/api/tablero/ia/chat"));
        assertEquals(Optional.empty(), EventosDeCambiosInterceptor.recursoDe("/api/notificaciones/3/leida"));
        assertEquals(Optional.empty(), EventosDeCambiosInterceptor.recursoDe("/otra/ruta"));
    }

    @Test
    void siSeCierraLaUnicaConexionYSeAbreOtraLaNuevaSigueRegistrada() {
        SseEmitter vieja = eventos.suscribir("despacho");
        eventos.quitar("despacho", vieja);
        eventos.suscribir("despacho");

        assertEquals(1, eventos.conexionesDe("despacho"));
    }
}
