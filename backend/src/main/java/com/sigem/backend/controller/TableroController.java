package com.sigem.backend.controller;

import com.sigem.backend.dto.ChatIaPedidoDTO;
import com.sigem.backend.dto.ChatIaRespuestaDTO;
import com.sigem.backend.service.ChatIaService;
import com.sigem.backend.service.ResumenIaService;
import com.sigem.backend.service.TableroService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/tablero")
public class TableroController {

    private final TableroService tableroService;
    private final ResumenIaService resumenIaService;
    private final ChatIaService chatIaService;

    public TableroController(TableroService tableroService, ResumenIaService resumenIaService,
                             ChatIaService chatIaService) {
        this.tableroService = tableroService;
        this.resumenIaService = resumenIaService;
        this.chatIaService = chatIaService;
    }

    // Tablero gerencial — resumen de insumos, reposiciones y equipos médicos (solo lectura)
    @GetMapping("/resumen")
    @PreAuthorize("hasAnyRole('DIR', 'ADM')")
    public ResponseEntity<Map<String, Object>> resumen(
            @RequestParam(value = "desde", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(value = "hasta", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(tableroService.resumen(desde, hasta));
    }

    // Tablero gerencial — ¿está configurada la IA? (para habilitar el botón)
    @GetMapping("/ia/estado")
    @PreAuthorize("hasAnyRole('DIR', 'ADM')")
    public ResponseEntity<Map<String, Object>> estadoIa() {
        return ResponseEntity.ok(resumenIaService.estado());
    }

    // Tablero gerencial — resumen del período con IA (solo datos agregados)
    @PostMapping("/ia/resumen")
    @PreAuthorize("hasAnyRole('DIR', 'ADM')")
    public ResponseEntity<Map<String, Object>> resumenIa(
            @RequestParam(value = "desde", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(value = "hasta", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok(resumenIaService.resumir(desde, hasta));
    }

    // Asistente IA — chat del Tablero gerencial, solo DIR (solo métricas agregadas del catálogo)
    @PostMapping("/ia/chat")
    @PreAuthorize("hasRole('DIR')")
    public ResponseEntity<ChatIaRespuestaDTO> chatIa(@Valid @RequestBody ChatIaPedidoDTO pedido) {
        return ResponseEntity.ok(chatIaService.responder(pedido));
    }
}
