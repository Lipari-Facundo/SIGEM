package com.sigem.backend.controller;

import jakarta.validation.Valid;
import com.sigem.backend.dto.IncidenteCreateDTO;
import com.sigem.backend.dto.IncidenteEdicionDTO;
import com.sigem.backend.dto.IncidenteEstadoDTO;
import com.sigem.backend.dto.IncidenteRechazoDTO;
import com.sigem.backend.dto.IncidenteReasignarDTO;
import com.sigem.backend.dto.IncidenteCancelacionDTO;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.Incidente;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.service.GuardiaService;
import com.sigem.backend.service.IncidenteService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/incidentes")
public class IncidenteController {

    private final IncidenteService incidenteService;
    private final GuardiaService guardiaService;

    public IncidenteController(IncidenteService incidenteService, GuardiaService guardiaService) {
        this.incidenteService = incidenteService;
        this.guardiaService = guardiaService;
    }

    // Incidentes asignados al enfermero logueado
    @GetMapping("/asignados")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<Incidente>> asignados(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(incidenteService.listarAsignados(usuario));
    }

    // Guardias activas para el despachador
    @GetMapping("/guardias-disponibles")
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<List<Guardia>> guardiasDisponibles() {
        return ResponseEntity.ok(incidenteService.listarGuardiasActivas());
    }

    // Seguimiento total (DES) filtrado por incidentes relacionados al despachador
    @GetMapping("/seguimiento")
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<List<Incidente>> seguimiento() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication != null ? authentication.getPrincipal() : null;
        if (!(principal instanceof Usuario usuario)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(incidenteService.listarSeguimiento());
    }

    // Editar datos de un incidente abierto (DES)
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<Incidente> editar(@PathVariable Long id, @Valid @RequestBody IncidenteEdicionDTO dto,
                                            @AuthenticationPrincipal Usuario usuario) {
        guardiaService.exigirGuardiaDespachoActiva(usuario);
        return ResponseEntity.ok(incidenteService.editar(id, dto));
    }

    // Crear incidente (DES)
    @PostMapping
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<Incidente> crear(
            @Valid @RequestBody IncidenteCreateDTO dto,
            @AuthenticationPrincipal Usuario usuario) {
        guardiaService.exigirGuardiaDespachoActiva(usuario);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(incidenteService.crearIncidente(dto, usuario));
    }

    // Incidentes globales para Directivo/Gerencia/Administrador
    @GetMapping
    @PreAuthorize("hasAnyRole('DIR','ADM')")
    public ResponseEntity<List<Incidente>> listarTodos() {
        return ResponseEntity.ok(incidenteService.listarTodos());
    }

    @GetMapping("/metricas-ugl")
    @PreAuthorize("hasAnyRole('DIR','ADM')")
    public ResponseEntity<Map<String, Object>> metricasUGL() {
        return ResponseEntity.ok(incidenteService.getGlobalMetrics());
    }

    // Cambiar estado: aceptar (EN_PROCESO), rechazar (RECHAZADO), finalizar (FINALIZADO)
    @PutMapping("/{id}/estado")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<Incidente> cambiarEstado(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody IncidenteEstadoDTO dto) {
        return ResponseEntity.ok(
                incidenteService.actualizarEstado(id, usuario, dto.getEstado()));
    }

    @PutMapping("/{id}/rechazar")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<Incidente> rechazar(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody IncidenteRechazoDTO dto) {
        return ResponseEntity.ok(incidenteService.rechazarIncidente(id, usuario, dto.getMotivo()));
    }

    @PutMapping("/{id}/llegada")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<Incidente> marcarLlegada(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(incidenteService.marcarLlegada(id, usuario));
    }

    @PutMapping("/{id}/reasignar")
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<Incidente> reasignar(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody IncidenteReasignarDTO dto) {
        guardiaService.exigirGuardiaDespachoActiva(usuario);
        return ResponseEntity.ok(incidenteService.reasignarIncidente(id, dto.getGuardiaId(), usuario));
    }

    @PutMapping("/{id}/cancelar")
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<Incidente> cancelar(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody IncidenteCancelacionDTO dto) {
        guardiaService.exigirGuardiaDespachoActiva(usuario);
        return ResponseEntity.ok(incidenteService.cancelarIncidente(id, dto.getMotivo()));
    }

    @GetMapping("/pendientes-reasignacion")
    @PreAuthorize("hasRole('DES')")
    public ResponseEntity<List<Incidente>> pendientesReasignacion() {
        return ResponseEntity.ok(incidenteService.listarPendientesReasignacion());
    }

    // Atenciones del día — tabla resumen del enfermero logueado
    @GetMapping("/atenciones-hoy")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<Incidente>> atencionesDel(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(incidenteService.atencionesDel(usuario));
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('ADM','DIR')")
    public ResponseEntity<Map<String, Object>> dashboard(
            @RequestParam(value = "startDate", required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                    java.time.LocalDate startDate,
            @RequestParam(value = "endDate", required = false)
            @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                    java.time.LocalDate endDate
    ) {
        // Días en hora de Argentina, igual que el resto del tablero (las fechas se guardan en UTC)
        java.time.LocalDateTime start = com.sigem.backend.service.TableroService.inicioUtc(startDate);
        java.time.LocalDateTime end   = com.sigem.backend.service.TableroService.finInclusivoUtc(endDate);
        return ResponseEntity.ok(incidenteService.getDashboardData(start, end));
    }
}