package com.sigem.backend.config;

import com.sigem.backend.service.EventosTiempoRealService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;
import java.util.Set;

/**
 * Después de cada pedido que cambia datos (POST, PUT, PATCH, DELETE) y salió bien, avisa por el canal
 * de tiempo real qué recurso cambió. Corre al terminar el controlador, cuando la transacción del
 * servicio ya se confirmó, así las pantallas que recargan ven el dato nuevo.
 */
@Component
public class EventosDeCambiosInterceptor implements HandlerInterceptor {

    /** Rutas que no cambian datos compartidos entre roles. */
    private static final Set<String> SIN_AVISO = Set.of("auth", "eventos", "notificaciones");
    private static final Set<String> METODOS_DE_LECTURA = Set.of("GET", "HEAD", "OPTIONS");

    private final EventosTiempoRealService eventos;

    public EventosDeCambiosInterceptor(EventosTiempoRealService eventos) {
        this.eventos = eventos;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (ex != null || METODOS_DE_LECTURA.contains(request.getMethod()) || response.getStatus() >= 400) return;
        recursoDe(request.getRequestURI()).ifPresent(eventos::datosActualizados);
    }

    /** "incidentes" para /api/incidentes/12/reasignar; vacío si la ruta no anuncia cambios. */
    public static Optional<String> recursoDe(String ruta) {
        if (ruta == null || !ruta.startsWith("/api/")) return Optional.empty();
        String[] tramos = ruta.substring("/api/".length()).split("/");
        String recurso = tramos[0];
        if (recurso.isBlank() || SIN_AVISO.contains(recurso)) return Optional.empty();
        // El chat del Asistente IA es un POST que solo consulta.
        if ("tablero".equals(recurso) && tramos.length > 1 && "ia".equals(tramos[1])) return Optional.empty();
        return Optional.of(recurso);
    }
}
