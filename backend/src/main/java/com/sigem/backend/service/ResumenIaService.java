package com.sigem.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sigem.backend.exception.ServicioNoDisponibleException;
import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.Movil;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Resumen en lenguaje natural del Tablero gerencial. Solo se envían datos agregados (conteos, motivos,
 * números internos de móviles, insumos y equipos): nunca nombres de pacientes ni datos del personal.
 */
@Service
public class ResumenIaService {

    /** Mismo período pedido dentro de este lapso: se devuelve el resumen ya generado (ahorra costo). */
    static final Duration VIGENCIA = Duration.ofMinutes(10);
    private static final int MAX_EN_MEMORIA = 50;

    static final String INSTRUCCIONES = """
            Sos analista de operaciones de un servicio de emergencias médicas prehospitalarias (SIGEM).
            Recibís datos agregados del tablero gerencial de un período, en JSON. Escribí un resumen
            ejecutivo para la dirección, en español rioplatense formal (voseo), con este formato exacto:

            ## Panorama
            Dos o tres oraciones con lo principal del período.

            ## Puntos de atención
            - Entre dos y cuatro viñetas con lo que requiere acción (insumos bajo mínimo, equipos fuera
              de servicio, pedidos pendientes, concentración de incidentes en un día, motivo o móvil).

            ## Recomendaciones
            - Entre una y tres viñetas concretas y realizables.

            Reglas: usá solo los datos recibidos, citá cifras exactas y no inventes causas ni datos.
            Si un bloque no tiene datos, decilo en una frase. Máximo 220 palabras. Sin saludos ni cierre.
            Estados: OPERATIVO, EN_SERVICIO, EN_TRASLADO, EN_MANTENIMIENTO, FUERA_DE_SERVICIO (móviles);
            PENDIENTE, EN_PROCESO, PARCIAL, COMPLETADA, RECHAZADA, CANCELADA (pedidos de reposición).""";

    private final ClienteIa clienteIa;
    private final TableroService tableroService;
    private final IncidenteService incidenteService;
    private final MovilService movilService;
    private final ObjectMapper objectMapper;
    private final Map<String, Map<String, Object>> generados = new ConcurrentHashMap<>();

    public ResumenIaService(ClienteIa clienteIa, TableroService tableroService, IncidenteService incidenteService,
                            MovilService movilService, ObjectMapper objectMapper) {
        this.clienteIa = clienteIa;
        this.tableroService = tableroService;
        this.incidenteService = incidenteService;
        this.movilService = movilService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> estado() {
        Map<String, Object> estado = new LinkedHashMap<>();
        estado.put("habilitada", clienteIa.configurado());
        return estado;
    }

    public Map<String, Object> resumir(LocalDate desde, LocalDate hasta) {
        if (!clienteIa.configurado()) {
            throw new ServicioNoDisponibleException("La IA no está configurada en este servidor. Pedile al administrador que cargue la clave");
        }
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta");
        }
        String clave = desde + "|" + hasta;
        Map<String, Object> previo = generados.get(clave);
        if (previo != null && Duration.between((Instant) previo.get("generadoEn"), Instant.now()).compareTo(VIGENCIA) < 0) {
            return previo;
        }

        String texto = clienteIa.generar(INSTRUCCIONES, "Período: " + describir(desde, hasta) + "\nDatos:\n" + aJson(datos(desde, hasta)));

        Map<String, Object> resultado = new LinkedHashMap<>();
        resultado.put("resumen", texto);
        resultado.put("desde", desde);
        resultado.put("hasta", hasta);
        resultado.put("modelo", clienteIa.modelo());
        resultado.put("generadoEn", Instant.now());
        if (generados.size() >= MAX_EN_MEMORIA) generados.clear();
        generados.put(clave, resultado);
        return resultado;
    }

    /** Lo que ve la IA: los mismos agregados que muestra el tablero. */
    Map<String, Object> datos(LocalDate desde, LocalDate hasta) {
        Map<String, Object> incidentes = new LinkedHashMap<>(incidenteService.getDashboardData(
                desde == null ? null : desde.atStartOfDay(),
                hasta == null ? null : hasta.atTime(LocalTime.MAX)));

        Map<String, Long> flota = movilService.listarTodos().stream()
                .map(ResumenIaService::estadoDe)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(EstadoMovil::name, LinkedHashMap::new, Collectors.counting()));

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("incidentes", incidentes);
        datos.put("flotaPorEstado", flota);
        datos.putAll(tableroService.resumen(desde, hasta));
        return datos;
    }

    private static EstadoMovil estadoDe(Movil movil) {
        return movil.getEstado() != null ? movil.getEstado() : movil.getEstadoMovil();
    }

    private static String describir(LocalDate desde, LocalDate hasta) {
        if (desde == null && hasta == null) return "todo el historial";
        if (desde == null) return "hasta el " + hasta;
        if (hasta == null) return "desde el " + desde;
        return "del " + desde + " al " + hasta;
    }

    private String aJson(Object datos) {
        try {
            return objectMapper.writeValueAsString(datos);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudieron preparar los datos del resumen", e);
        }
    }
}
