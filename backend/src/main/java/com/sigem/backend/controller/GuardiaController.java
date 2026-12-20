package com.sigem.backend.controller;

import jakarta.validation.Valid;
import com.sigem.backend.dto.GuardiaDTO;
import com.sigem.backend.dto.PanelEnfermeroDTO;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.service.GuardiaService;
import com.sigem.backend.service.PanelEnfermerosService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/guardias")
public class GuardiaController {

    private final GuardiaService guardiaService;
    private final PanelEnfermerosService panelEnfermerosService;

    public GuardiaController(GuardiaService guardiaService, PanelEnfermerosService panelEnfermerosService) {
        this.guardiaService = guardiaService;
        this.panelEnfermerosService = panelEnfermerosService;
    }

    @GetMapping("/mias")
    @PreAuthorize("hasAnyRole('ENF', 'JEF', 'DES')")
    public ResponseEntity<List<Guardia>> misGuardias(@AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(guardiaService.listarDeUsuario(usuario));
    }

    // Panel del coordinador: actividad de los enfermeros (guardia, móvil e incidentes activos)
    @GetMapping("/panel-enfermeros")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<List<PanelEnfermeroDTO>> panelEnfermeros() {
        return ResponseEntity.ok(panelEnfermerosService.listar());
    }

    // Catálogo de turnos con disponibilidad según la hora del servidor (validación de reloj)
    @GetMapping("/turnos")
    @PreAuthorize("hasAnyRole('ENF', 'JEF', 'DES')")
    public ResponseEntity<Map<String, Object>> turnos() {
        return ResponseEntity.ok(guardiaService.turnosDisponibles());
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ENF', 'JEF', 'DES')")
    public ResponseEntity<Guardia> iniciarGuardia(@AuthenticationPrincipal Usuario usuario,
                                                  @Valid @RequestBody GuardiaDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(guardiaService.iniciarGuardia(usuario, dto));
    }

    @PutMapping("/{id}/finalizar")
    @PreAuthorize("hasAnyRole('ENF', 'JEF', 'DES')")
    public ResponseEntity<Guardia> finalizarGuardia(@PathVariable Long id,
                                                    @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(guardiaService.finalizarGuardia(id, usuario));
    }
}
