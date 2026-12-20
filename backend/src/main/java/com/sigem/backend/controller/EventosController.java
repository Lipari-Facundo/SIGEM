package com.sigem.backend.controller;

import com.sigem.backend.model.Usuario;
import com.sigem.backend.service.EventosTiempoRealService;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Canal de tiempo real: una conexión SSE por sesión abierta, con el token de esa sesión. */
@RestController
@RequestMapping("/api/eventos")
public class EventosController {

    private final EventosTiempoRealService eventos;

    public EventosController(EventosTiempoRealService eventos) {
        this.eventos = eventos;
    }

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("isAuthenticated()")
    public SseEmitter suscribir(@AuthenticationPrincipal Usuario usuario) {
        return eventos.suscribir(usuario.getUsername());
    }
}
