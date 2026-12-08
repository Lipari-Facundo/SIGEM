package com.sigem.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sigem.backend.exception.ServicioNoDisponibleException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResumenIaServiceTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 12, 7);

    @Mock private ClienteIa clienteIa;
    @Mock private TableroService tableroService;
    @Mock private IncidenteService incidenteService;
    @Mock private MovilService movilService;

    private ResumenIaService service;

    @BeforeEach
    void setUp() {
        service = new ResumenIaService(clienteIa, tableroService, incidenteService, movilService,
                new ObjectMapper().findAndRegisterModules());
        Map<String, Long> flota = new LinkedHashMap<>();
        flota.put("OPERATIVO", 0L);
        flota.put("EN_MANTENIMIENTO", 1L);
        when(movilService.contarPorEstado()).thenReturn(flota);
        when(incidenteService.getDashboardData(any(), any())).thenReturn(Map.of("totalIncidents", 3L, "mostFrequentMotive", "Dolor torácico"));
        when(tableroService.resumen(DESDE, HASTA)).thenReturn(Map.of("insumos", Map.of("bajoMinimo", 2)));
        when(clienteIa.modelo()).thenReturn("claude-haiku-5-5");
    }

    @Test
    void sinClaveAvisaQueNoEstaConfiguradaYNoLlamaALaIa() {
        when(clienteIa.configurado()).thenReturn(false);

        assertEquals(false, service.estado().get("habilitada"));
        assertThrows(ServicioNoDisponibleException.class, () -> service.resumir(DESDE, HASTA));
        verify(clienteIa, never()).generar(anyString(), anyString());
    }

    @Test
    void mandaALaIaSoloLosAgregadosDelPeriodoSinTextoLibreYDevuelveElTexto() {
        when(clienteIa.configurado()).thenReturn(true);
        when(clienteIa.generar(anyString(), anyString())).thenReturn("## Panorama\nTres incidentes.");

        Map<String, Object> resultado = service.resumir(DESDE, HASTA);

        ArgumentCaptor<String> contenido = ArgumentCaptor.forClass(String.class);
        verify(clienteIa).generar(anyString(), contenido.capture());
        String enviado = contenido.getValue();
        assertTrue(enviado.contains("del 2026-12-01 al 2026-12-07"));
        assertTrue(enviado.contains("\"EN_MANTENIMIENTO\":1"));
        assertTrue(enviado.contains("\"bajoMinimo\":2"));
        assertTrue(enviado.contains("\"totalIncidents\":3"));
        assertFalse(enviado.contains("OPERATIVO"), "los estados sin móviles no se envían");
        assertFalse(enviado.contains("Dolor torácico"), "el motivo es texto libre y no se envía");
        assertFalse(enviado.contains("dni"));
        assertEquals("## Panorama\nTres incidentes.", resultado.get("resumen"));
        assertEquals("claude-haiku-5-5", resultado.get("modelo"));
    }

    @Test
    void elMismoPeriodoPedidoDosVecesSeGeneraUnaSolaVez() {
        when(clienteIa.configurado()).thenReturn(true);
        when(clienteIa.generar(anyString(), anyString())).thenReturn("Resumen");

        service.resumir(DESDE, HASTA);
        service.resumir(DESDE, HASTA);

        verify(clienteIa, times(1)).generar(anyString(), anyString());
    }

    @Test
    void pasadoElTopePorHoraNoGeneraMasResumenes() {
        when(clienteIa.configurado()).thenReturn(true);
        when(clienteIa.generar(anyString(), anyString())).thenReturn("Resumen");
        when(tableroService.resumen(any(), any())).thenReturn(Map.of());

        for (int i = 0; i < ResumenIaService.MAX_POR_HORA; i++) {
            service.resumir(DESDE.minusDays(i), HASTA);
        }

        assertThrows(ServicioNoDisponibleException.class, () -> service.resumir(DESDE.minusDays(100), HASTA));
        verify(clienteIa, times(ResumenIaService.MAX_POR_HORA)).generar(anyString(), anyString());
    }

    @Test
    void rangoInvertidoEsUnErrorDeDatosYNoLlamaALaIa() {
        when(clienteIa.configurado()).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.resumir(HASTA, DESDE));
        verify(clienteIa, never()).generar(anyString(), anyString());
    }
}
