package com.sigem.backend.controller;

import jakarta.validation.Valid;
import com.sigem.backend.dto.MovilBajaDTO;
import com.sigem.backend.dto.MovilDTO;
import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.Movil;
import com.sigem.backend.service.MovilService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/moviles")
public class MovilController {

    private final MovilService movilService;

    public MovilController(MovilService movilService) {
        this.movilService = movilService;
    }

    // PP1-76 — Consultar Móviles (ADM ve todos)
    @GetMapping
    @PreAuthorize("hasAnyRole('ADM', 'DES')")
    public ResponseEntity<List<Movil>> listar() {
        return ResponseEntity.ok(movilService.listarTodos());
    }

    // PP1-75 — Historial de móviles dados de baja, con fecha y motivo (solo ADM)
    @GetMapping("/bajas")
    @PreAuthorize("hasRole('ADM')")
    public ResponseEntity<List<Movil>> listarDadosDeBaja() {
        return ResponseEntity.ok(movilService.listarDadosDeBaja());
    }

    // Para asignación de incidentes y guardia — solo operativos (Sprint 3)
    @GetMapping("/operativos")
    @PreAuthorize("hasAnyRole('ADM', 'DES', 'ENF', 'JEF')")
    public ResponseEntity<List<Movil>> listarOperativos() {
        return ResponseEntity.ok(movilService.listarOperativos());
    }

    @GetMapping("/metricas-estado")
    @PreAuthorize("hasAnyRole('ADM', 'DIR')")
    public ResponseEntity<Map<String, Long>> contarPorEstado() {
        return ResponseEntity.ok(movilService.contarPorEstado());
    }

    // PP1-73 — Registrar Móvil (solo ADM)
    @PostMapping
    @PreAuthorize("hasRole('ADM')")
    public ResponseEntity<Movil> registrar(@Valid @RequestBody MovilDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(movilService.registrar(dto));
    }

    // PP1-74 — Modificar Móvil (solo ADM)
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADM')")
    public ResponseEntity<Movil> modificar(@PathVariable Long id, @Valid @RequestBody MovilDTO dto) {
        return ResponseEntity.ok(movilService.modificar(id, dto));
    }

    // PP1-41 — Cambiar estado (ADM y DES/UGL)
    @PutMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('ADM', 'DES')")
    public ResponseEntity<Movil> cambiarEstado(@PathVariable Long id,
                                               @RequestBody MovilDTO dto) {
        return ResponseEntity.ok(movilService.cambiarEstado(id, dto.getEstadoMovil()));
    }

    // PP1-75 — Dar de baja un Móvil (solo ADM). Baja lógica con motivo: el historial se conserva.
    @PutMapping("/{id}/baja")
    @PreAuthorize("hasRole('ADM')")
    public ResponseEntity<Movil> darDeBaja(@PathVariable Long id, @Valid @RequestBody MovilBajaDTO dto) {
        return ResponseEntity.ok(movilService.darDeBaja(id, dto.getMotivo()));
    }
}