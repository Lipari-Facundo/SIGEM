package com.sigem.backend.controller;

import com.sigem.backend.dto.ConsumoBatchDTO;
import com.sigem.backend.dto.ConsumoInsumoDTO;
import com.sigem.backend.dto.EstadoControlGuardiaDTO;
import com.sigem.backend.dto.ExcepcionControlDTO;
import com.sigem.backend.dto.EquipoOperativoMovilDTO;
import com.sigem.backend.dto.InsumoStockDTO;
import com.sigem.backend.dto.StockDepositoDTO;
import com.sigem.backend.dto.ReposicionCreateDTO;
import com.sigem.backend.dto.ReposicionEntregaDTO;
import com.sigem.backend.dto.ReposicionInternaUpdateDTO;
import com.sigem.backend.dto.ReposicionRechazoDTO;
import com.sigem.backend.dto.SolicitudReposicionDTO;
import com.sigem.backend.dto.SugerenciaReposicionDTO;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.service.InventarioMovilService;
import com.sigem.backend.service.MovilService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventario")
public class InventarioMovilController {

    private final InventarioMovilService inventarioMovilService;
    private final MovilService movilService;

    public InventarioMovilController(InventarioMovilService inventarioMovilService,
                                     MovilService movilService) {
        this.inventarioMovilService = inventarioMovilService;
        this.movilService = movilService;
    }

    @GetMapping("/mi-movil")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<InsumoStockDTO>> inventarioDeMiMovil(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.obtenerInventarioDeMiMovil(usuario));
    }

    @GetMapping("/mi-movil/estado-control")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<EstadoControlGuardiaDTO> estadoControlGuardia(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.obtenerEstadoControlGuardia(usuario));
    }

    // Excepción al control del móvil: habilita aceptar el incidente en curso sin el control
    @PostMapping("/mi-movil/excepcion-control")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<EstadoControlGuardiaDTO> registrarExcepcionControl(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody ExcepcionControlDTO dto) {
        return ResponseEntity.ok(inventarioMovilService.registrarExcepcionControl(usuario, dto.getMotivo()));
    }

    @GetMapping("/mi-movil/equipos-medicos")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<EquipoOperativoMovilDTO> equiposMedicosDeMiMovil(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.obtenerEquiposMedicosDeMiMovil(usuario));
    }

    @GetMapping("/movil/{movilId}")
    @PreAuthorize("hasAnyRole('ADM', 'DES')")
    public ResponseEntity<List<InsumoStockDTO>> inventarioDeMovil(@PathVariable Long movilId) {
        Movil movil = movilService.buscarPorId(movilId);
        return ResponseEntity.ok(inventarioMovilService.obtenerInventarioDeMovil(
                movil.getId(), movil.getTipoMovil()));
    }

    @PostMapping("/movil/{movilId}/inicializar")
    @PreAuthorize("hasRole('ADM')")
    public ResponseEntity<Void> inicializar(@PathVariable Long movilId) {
        Movil movil = movilService.buscarPorId(movilId);
        inventarioMovilService.inicializarStockMovil(movil);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/consumo")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<ConsumoInsumoDTO>> registrarConsumo(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody ConsumoBatchDTO dto) {
        return ResponseEntity.ok(inventarioMovilService.registrarConsumo(usuario, dto));
    }

    @GetMapping("/mi-movil/historial")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<ConsumoInsumoDTO>> historialDeMiMovil(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.obtenerHistorialDeMiMovil(usuario));
    }

    @GetMapping("/movil/{movilId}/historial")
    @PreAuthorize("hasAnyRole('ADM', 'DES')")
    public ResponseEntity<List<ConsumoInsumoDTO>> historialDeMovil(@PathVariable Long movilId) {
        return ResponseEntity.ok(inventarioMovilService.obtenerHistorialDeMovil(movilId));
    }

    @GetMapping("/mi-movil/sugerencia-reposicion")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<SugerenciaReposicionDTO>> sugerenciaReposicion(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.sugerirReposicionParaMiMovil(usuario));
    }

    @PostMapping("/reposicion")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<SolicitudReposicionDTO> crearReposicion(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody ReposicionCreateDTO dto) {
        return ResponseEntity.ok(inventarioMovilService.crearSolicitudReposicion(usuario, dto));
    }

    @GetMapping("/reposicion-interna/catalogo")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<List<StockDepositoDTO>> catalogoReposicionInterna(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.catalogoReposicionEnfermeria(usuario));
    }

    @PostMapping("/reposicion-interna")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> crearReposicionInterna(
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody ReposicionCreateDTO dto) {
        return ResponseEntity.ok(inventarioMovilService.crearSolicitudInterna(usuario, dto));
    }

    @GetMapping("/reposicion-interna")
    @PreAuthorize("hasAnyRole('JEF', 'ADM')")
    public ResponseEntity<List<SolicitudReposicionDTO>> listarReposicionesInternas(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.listarSolicitudesInternas(usuario));
    }

    @GetMapping("/reposicion-interna/archivadas")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<List<SolicitudReposicionDTO>> listarReposicionesInternasArchivadas(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.listarSolicitudesInternasArchivadas(usuario));
    }

    @PatchMapping("/reposicion-interna/{id}/toggle-archivo")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> alternarArchivoReposicionInterna(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.alternarArchivoSolicitudInterna(id, usuario));
    }

    @PutMapping("/reposicion-interna/{id}")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> actualizarReposicionInterna(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody ReposicionInternaUpdateDTO dto) {
        return ResponseEntity.ok(inventarioMovilService.actualizarSolicitudInterna(id, usuario, dto));
    }

    // Auditoría del administrador: activas y archivadas
    @GetMapping("/reposicion-interna/historial-completo")
    @PreAuthorize("hasRole('ADM')")
    public ResponseEntity<List<SolicitudReposicionDTO>> historialCompletoReposicionesInternas() {
        return ResponseEntity.ok(inventarioMovilService.listarSolicitudesInternasHistorialCompleto());
    }

    // Detalle de una solicitud interna
    @GetMapping("/reposicion-interna/{id}")
    @PreAuthorize("hasAnyRole('JEF', 'ADM')")
    public ResponseEntity<SolicitudReposicionDTO> detalleReposicionInterna(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.obtenerSolicitudInterna(id, usuario));
    }

    // Reabastecer: registra lo recibido de una solicitud interna y suma al depósito central
    @PostMapping("/reposicion-interna/{id}/reabastecer")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> reabastecerReposicionInterna(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario,
            @Valid @RequestBody ReposicionEntregaDTO dto) {
        return ResponseEntity.ok(inventarioMovilService.reabastecerSolicitudInterna(id, usuario, dto));
    }

    @GetMapping("/reposicion-interna/{id}/export/pdf")
    @PreAuthorize("hasAnyRole('JEF', 'ADM')")
    public ResponseEntity<byte[]> exportarReposicionInternaPdf(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        byte[] pdf = inventarioMovilService.exportarSolicitudInternaPdf(id, usuario);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"solicitud-interna-" + id + ".pdf\"")
                .body(pdf);
    }

    @GetMapping("/reposicion/mias")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<List<SolicitudReposicionDTO>> misReposiciones(
            @AuthenticationPrincipal Usuario usuario,
            @RequestParam(required = false) Boolean archivadas) {
        return ResponseEntity.ok(archivadas == null
                ? inventarioMovilService.listarMisSolicitudes(usuario)
                : inventarioMovilService.listarMisSolicitudes(usuario, archivadas));
    }

    @PatchMapping("/reposicion/mias/{id}/archivar")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<SolicitudReposicionDTO> archivarMiReposicion(
            @PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.cambiarArchivoMiSolicitud(id, usuario, true));
    }

    @PatchMapping("/reposicion/mias/{id}/desarchivar")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<SolicitudReposicionDTO> desarchivarMiReposicion(
            @PathVariable Long id, @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.cambiarArchivoMiSolicitud(id, usuario, false));
    }

    @GetMapping("/reposicion/mias/{id}")
    @PreAuthorize("hasRole('ENF')")
    public ResponseEntity<SolicitudReposicionDTO> miReposicion(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.obtenerMiSolicitud(id, usuario));
    }

    @GetMapping("/reposicion/pendientes")
    @PreAuthorize("hasAnyRole('JEF', 'ADM')")
    public ResponseEntity<List<SolicitudReposicionDTO>> reposicionesPendientes(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.listarSolicitudesPendientes(usuario));
    }

    @GetMapping("/reposicion/historial")
    @PreAuthorize("hasAnyRole('JEF', 'ADM')")
    public ResponseEntity<List<SolicitudReposicionDTO>> historialReposiciones(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.listarHistorialSolicitudesReposicion(usuario));
    }

    @PatchMapping("/reposicion/{id}/archivar")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<Void> archivarReposicion(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        inventarioMovilService.archivarSolicitudReposicion(id, usuario);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/reposicion/archivadas")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<List<SolicitudReposicionDTO>> reposicionesArchivadas(
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.listarHistorialArchivado(usuario));
    }

    @PatchMapping("/reposicion/{id}/desarchivar")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<Void> desarchivarReposicion(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        inventarioMovilService.desarchivarSolicitudReposicion(id, usuario);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/reposicion/{id}/catalogo-edicion")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<List<InsumoStockDTO>> catalogoEdicionReposicion(
            @PathVariable Long id,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.catalogoEdicionSolicitudReposicion(id, usuario));
    }

    @PutMapping("/reposicion/{id}")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> modificarReposicion(
            @PathVariable Long id,
            @Valid @RequestBody ReposicionCreateDTO dto,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.modificarSolicitudReposicion(id, dto, usuario));
    }

    @PostMapping("/reposicion/{id}/entregas")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> entregarReposicion(
            @PathVariable Long id,
            @Valid @RequestBody ReposicionEntregaDTO dto,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.entregarSolicitudReposicion(id, dto, usuario));
    }

    @PutMapping("/reposicion/{id}/rechazar")
    @PreAuthorize("hasRole('JEF')")
    public ResponseEntity<SolicitudReposicionDTO> rechazarReposicion(
            @PathVariable Long id,
            @Valid @RequestBody ReposicionRechazoDTO dto,
            @AuthenticationPrincipal Usuario usuario) {
        return ResponseEntity.ok(inventarioMovilService.rechazarSolicitudReposicion(id, dto.getMotivo(), usuario));
    }
}