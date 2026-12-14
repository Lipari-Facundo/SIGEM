package com.sigem.backend.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sigem.backend.exception.ServicioNoDisponibleException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * Resumen en lenguaje natural del Tablero gerencial. Solo se envían datos agregados (conteos por día,
 * números internos de móviles, estados, insumos y equipos): nunca texto libre de los incidentes,
 * nombres de pacientes ni datos del personal.
 */
@Service
public class ResumenIaService {

    /** Mismo período pedido dentro de este lapso: se devuelve el resumen ya generado (ahorra costo). */
    static final Duration VIGENCIA = Duration.ofMinutes(10);
    private static final int MAX_EN_MEMORIA = 50;
    /** Tope de resúmenes nuevos por hora en todo el servidor (control de gasto). */
    static final int MAX_POR_HORA = 30;

    static final String INSTRUCCIONES = """
            Sos analista de operaciones de un servicio de emergencias médicas prehospitalarias (SIGEM).
            Recibís datos agregados del tablero gerencial de un período, en JSON. Escribí un resumen
            ejecutivo para la dirección, en español rioplatense formal (voseo), con este formato exacto:

            ## Panorama
            Dos o tres oraciones con lo principal del período.

            ## Puntos de atención
            - Entre dos y cuatro viñetas con lo que requiere acción (insumos bajo mínimo, equipos fuera
              de servicio, pedidos pendientes, concentración de incidentes en un día o en un móvil).

            ## Recomendaciones
            - Entre una y tres viñetas concretas y realizables.

            Reglas: usá solo los datos recibidos, citá cifras exactas y no inventes causas ni datos.
            Si un bloque no tiene datos, decilo en una frase. Máximo 220 palabras. Sin saludos ni cierre.
            Estados: OPERATIVO, EN_SERVICIO, EN_TRASLADO, EN_MANTENIMIENTO, FUERA_DE_SERVICIO (móviles);
            PENDIENTE, EN_PROCESO, PARCIAL, COMPLETADA, RECHAZADA, CANCELADA (pedidos de reposición);
            OPERATIVO (asignado a un móvil), DISPONIBLE, MANTENIMIENTO, AVERIADO, BAJA (equipos médicos).""";

    private final ClienteIa clienteIa;
    private final TableroService tableroService;
    private final IncidenteService incidenteService;
    private final MovilService movilService;
    private final ObjectMapper objectMapper;
    private final Map<String, Map<String, Object>> generados = new ConcurrentHashMap<>();
    private final Deque<Instant> recientes = new ArrayDeque<>();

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
        Map<String, Object> previo = vigente(clave);
        if (previo != null) return previo;
        // De a uno: dos pedidos iguales al mismo tiempo generan un solo resumen
        synchronized (this) {
            previo = vigente(clave);
            if (previo != null) return previo;
            registrarUso();
            return generar(clave, desde, hasta);
        }
    }

    private Map<String, Object> vigente(String clave) {
        Map<String, Object> previo = generados.get(clave);
        return previo != null && Duration.between((Instant) previo.get("generadoEn"), Instant.now()).compareTo(VIGENCIA) < 0
                ? previo : null;
    }

    private void registrarUso() {
        Instant ahora = Instant.now();
        while (!recientes.isEmpty() && recientes.peekFirst().isBefore(ahora.minus(Duration.ofHours(1)))) {
            recientes.pollFirst();
        }
        if (recientes.size() >= MAX_POR_HORA) {
            throw new ServicioNoDisponibleException("Se alcanzó el límite de resúmenes con IA de la última hora. Probá más tarde");
        }
        recientes.addLast(ahora);
    }

    private Map<String, Object> generar(String clave, LocalDate desde, LocalDate hasta) {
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
                TableroService.inicioUtc(desde), TableroService.finInclusivoUtc(hasta)));
        // Los motivos son texto libre del despachador (pueden traer nombres o direcciones): no se envían
        incidentes.remove("motives");
        incidentes.remove("mostFrequentMotive");

        // Igual que la pestaña Flota del tablero (estado operativo vigente de cada móvil)
        Map<String, Long> flota = new LinkedHashMap<>(movilService.contarPorEstado());
        flota.values().removeIf(cantidad -> cantidad == null || cantidad == 0);

        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("incidentes", incidentes);
        datos.put("flotaPorEstado", flota);
        datos.putAll(tableroService.resumen(desde, hasta));
        return datos;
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
