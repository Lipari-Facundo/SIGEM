package com.sigem.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Canal de tiempo real (Server-Sent Events). Cada sesión abierta (un navegador, una ventana de
 * incógnito) tiene su propia conexión, así dos sesiones del mismo usuario o de roles distintos no se
 * pisan. Los eventos solo dicen qué recurso cambió ("incidentes", "guardias", ...): cada pantalla
 * vuelve a pedir sus datos con su propio token, así nadie recibe información que su rol no puede ver.
 */
@Service
public class EventosTiempoRealService {

    private static final Logger log = LoggerFactory.getLogger(EventosTiempoRealService.class);

    /** El navegador reconecta solo al vencer; así no quedan conexiones colgadas indefinidamente. */
    static final long DURACION_CONEXION_MS = 30L * 60 * 1000;

    private final Map<String, Set<SseEmitter>> conexiones = new ConcurrentHashMap<>();

    /**
     * Los avisos se envían fuera del pedido que los generó y del hilo del scheduler: un navegador que
     * dejó de leer (red congestionada) no frena el guardado ni el cierre automático de guardias.
     */
    private final ExecutorService envios = Executors.newVirtualThreadPerTaskExecutor();

    public SseEmitter suscribir(String username) {
        SseEmitter emisor = new SseEmitter(DURACION_CONEXION_MS);
        // compute es atómico con quitar: la conexión nueva no puede caer en un conjunto ya descartado
        conexiones.compute(username, (u, emisores) -> {
            Set<SseEmitter> conjunto = emisores == null ? new CopyOnWriteArraySet<>() : emisores;
            conjunto.add(emisor);
            return conjunto;
        });
        emisor.onCompletion(() -> quitar(username, emisor));
        emisor.onTimeout(() -> {
            // Se completa para que Spring no lo trate como error: el navegador reconecta solo.
            quitar(username, emisor);
            emisor.complete();
        });
        emisor.onError(e -> quitar(username, emisor));
        enviar(username, emisor, SseEmitter.event().name("conectado").data("{\"tipo\":\"conectado\"}", MediaType.APPLICATION_JSON));
        return emisor;
    }

    void quitar(String username, SseEmitter emisor) {
        conexiones.computeIfPresent(username, (u, emisores) -> {
            emisores.remove(emisor);
            return emisores.isEmpty() ? null : emisores;
        });
    }

    /** Avisa a todas las sesiones abiertas que cambió un recurso, para que recarguen lo que muestran. */
    public void datosActualizados(String recurso) {
        String datos = "{\"tipo\":\"datos\",\"recurso\":\"" + recurso + "\"}";
        conexiones.forEach((username, emisores) -> emisores.forEach(emisor ->
                envios.execute(() -> enviar(username, emisor,
                        SseEmitter.event().name("datos").data(datos, MediaType.APPLICATION_JSON)))));
    }

    /** Latido para que los proxies (Render) no corten la conexión por inactividad. */
    @Scheduled(fixedRate = 25_000)
    public void latido() {
        conexiones.forEach((username, emisores) -> emisores.forEach(emisor ->
                envios.execute(() -> enviar(username, emisor, SseEmitter.event().comment("latido")))));
    }

    int conexionesDe(String username) {
        Set<SseEmitter> emisores = conexiones.get(username);
        return emisores == null ? 0 : emisores.size();
    }

    int conexionesTotales() {
        return conexiones.values().stream().mapToInt(Set::size).sum();
    }

    private void enviar(String username, SseEmitter emisor, SseEmitter.SseEventBuilder evento) {
        try {
            emisor.send(evento);
        } catch (IOException | IllegalStateException e) {
            // El navegador se fue (cerró la pestaña o perdió la red): se descarta esa conexión.
            log.debug("Conexión de tiempo real cerrada para {}", username);
            quitar(username, emisor);
            emisor.completeWithError(e);
        }
    }
}
