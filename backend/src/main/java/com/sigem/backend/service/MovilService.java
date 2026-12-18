package com.sigem.backend.service;

import com.sigem.backend.dto.MovilDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.exception.ResourceNotFoundException;
import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Movil;
import com.sigem.backend.repository.AsignacionEquipoRepository;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.MovilRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class MovilService {

    private final MovilRepository movilRepository;
    private final InventarioMovilService inventarioMovilService;
    private final AsignacionEquipoRepository asignacionEquipoRepository;
    private final GuardiaRepository guardiaRepository;

    public MovilService(MovilRepository movilRepository, InventarioMovilService inventarioMovilService,
                        AsignacionEquipoRepository asignacionEquipoRepository, GuardiaRepository guardiaRepository) {
        this.movilRepository = movilRepository;
        this.inventarioMovilService = inventarioMovilService;
        this.asignacionEquipoRepository = asignacionEquipoRepository;
        this.guardiaRepository = guardiaRepository;
    }

    // ─── Listar todos (sin los dados de baja) ─────────────────

    public List<Movil> listarTodos() {
        return movilRepository.findByFechaBajaIsNull();
    }

    // ─── Historial de bajas ───────────────────────────────────

    public List<Movil> listarDadosDeBaja() {
        return movilRepository.findByFechaBajaIsNotNullOrderByFechaBajaDesc();
    }

    public Map<String, Long> contarPorEstado() {
        Map<String, Long> resultado = new LinkedHashMap<>();
        for (EstadoMovil estado : EstadoMovil.values()) {
            resultado.put(estado.name(), movilRepository.countByEstadoMovilAndFechaBajaIsNull(estado));
        }
        return resultado;
    }

    // ─── Solo operativos (para asignación de incidentes) ──────

    public List<Movil> listarOperativos() {
        return movilRepository.findByEstadoMovil(EstadoMovil.OPERATIVO);
    }

    // ─── Buscar por ID ────────────────────────────────────────

    public Movil buscarPorId(Long id) {
        return movilRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Móvil no encontrado con id: " + id));
    }

    // ─── Registrar ────────────────────────────────────────────

    @Transactional
    public Movil registrar(MovilDTO dto) {
        validarCamposObligatorios(dto);

        if (movilRepository.existsByPatente(dto.getPatente())) {
            throw new RuntimeException("Ya existe un móvil con la patente: " + dto.getPatente()
                    + aclaracionBaja(movilRepository.existsByPatenteAndFechaBajaIsNotNull(dto.getPatente())));
        }
        if (movilRepository.existsByNumeroInterno(dto.getNumeroInterno())) {
            throw new RuntimeException("Ya existe un móvil con el número interno: " + dto.getNumeroInterno()
                    + aclaracionBaja(movilRepository.existsByNumeroInternoAndFechaBajaIsNotNull(dto.getNumeroInterno())));
        }

        Movil m = new Movil();
        mapearDesdeDTO(m, dto);
        Movil movilGuardado = movilRepository.save(m);
        inventarioMovilService.inicializarStockMovil(movilGuardado);
        return movilGuardado;
    }

    // ─── Modificar ────────────────────────────────────────────

    @Transactional
    public Movil modificar(Long id, MovilDTO dto) {
        validarCamposObligatorios(dto);

        Movil m = buscarPorId(id);
        validarNoDadoDeBaja(m);

        // Valida unicidad excluyendo el registro actual
        if (movilRepository.existsByPatenteAndIdNot(dto.getPatente(), id)) {
            throw new RuntimeException("Ya existe otro móvil con la patente: " + dto.getPatente());
        }
        if (movilRepository.existsByNumeroInternoAndIdNot(dto.getNumeroInterno(), id)) {
            throw new RuntimeException("Ya existe otro móvil con el número interno: " + dto.getNumeroInterno());
        }

        mapearDesdeDTO(m, dto);
        return movilRepository.save(m);
    }

    // ─── Cambiar estado (usado por UGL en Sprint 3) ───────────

    @Transactional
    public Movil cambiarEstado(Long id, EstadoMovil nuevoEstado) {
        Movil m = buscarPorId(id);
        validarNoDadoDeBaja(m);
        m.setEstadoMovil(nuevoEstado);
        return movilRepository.save(m);
    }

    // ─── Dar de baja (baja lógica) ────────────────────────────
    // El móvil no se borra: guardias, controles, incidentes y movimientos de equipos lo referencian.

    @Transactional
    public Movil darDeBaja(Long id, String motivo) {
        if (isBlank(motivo)) {
            throw new IllegalArgumentException("Indicá el motivo de la baja");
        }
        String motivoLimpio = motivo.trim();
        if (motivoLimpio.length() > 500) {
            throw new IllegalArgumentException("El motivo de la baja no puede superar los 500 caracteres");
        }
        // Lock del móvil: iniciar una guardia o asignar un equipo toman el mismo lock, así no se cuelan
        // entre estas validaciones y la baja.
        Movil m = movilRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Móvil no encontrado con id: " + id));
        validarNoDadoDeBaja(m);
        if (!asignacionEquipoRepository.findByMovilIdAndActivoTrue(id).isEmpty()) {
            throw new ResourceConflictException(
                    "El móvil tiene equipos médicos asignados: retiralos desde Equipos médicos antes de darlo de baja");
        }
        if (guardiaRepository.existsByMovilIdAndEstado(id, GuardiaEstado.ACTIVA)) {
            throw new ResourceConflictException("El móvil tiene una guardia en curso: finalizala antes de darlo de baja");
        }
        m.setFechaBaja(LocalDateTime.now());
        m.setMotivoBaja(motivoLimpio);
        m.setEstado(EstadoMovil.FUERA_DE_SERVICIO);
        m.setEstadoMovil(EstadoMovil.FUERA_DE_SERVICIO);
        return movilRepository.save(m);
    }

    // ─── Helpers privados ─────────────────────────────────────

    private static String aclaracionBaja(boolean dadoDeBaja) {
        return dadoDeBaja ? " (es un móvil dado de baja; no se puede reutilizar)" : "";
    }

    private void validarNoDadoDeBaja(Movil m) {
        if (m.isDadoDeBaja()) {
            throw new ResourceConflictException("El móvil " + m.getNumeroInterno() + " está dado de baja");
        }
    }

    private void validarCamposObligatorios(MovilDTO dto) {
        if (dto.getTipoMovil() == null)      throw new RuntimeException("El tipo de móvil es obligatorio");
        if (isBlank(dto.getMarca()))          throw new RuntimeException("La marca es obligatoria");
        if (isBlank(dto.getModelo()))         throw new RuntimeException("El modelo es obligatorio");
        if (isBlank(dto.getPatente()))        throw new RuntimeException("La patente es obligatoria");
        if (dto.getAnio() == null)            throw new RuntimeException("El año es obligatorio");
        if (isBlank(dto.getNumeroInterno()))  throw new RuntimeException("El número interno es obligatorio");
        if (dto.getFechaRegistro() == null)   throw new RuntimeException("La fecha de registro es obligatoria");
        if (isBlank(dto.getBaseOperativa()))  throw new RuntimeException("La base operativa es obligatoria");
    }

    private void mapearDesdeDTO(Movil m, MovilDTO dto) {
        m.setTipo(dto.getTipoMovil() != null ? dto.getTipoMovil().name() : null);
        m.setTipoMovil(dto.getTipoMovil());
        m.setMarca(dto.getMarca());
        m.setModelo(dto.getModelo());
        m.setPatente(dto.getPatente().toUpperCase().trim());
        m.setAnio(dto.getAnio());
        m.setNumeroInterno(dto.getNumeroInterno().toUpperCase().trim());
        m.setFechaRegistro(dto.getFechaRegistro());
        m.setBaseOperativa(dto.getBaseOperativa());
        m.setKilometraje(dto.getKilometrajeActual());
        m.setKilometrajeActual(dto.getKilometrajeActual());
        m.setCapacidadPacientes(dto.getCapacidadPacientes());
        m.setObservaciones(dto.getObservaciones());
        EstadoMovil estadoValor = dto.getEstadoMovil() != null
                ? dto.getEstadoMovil()
                : (m.getEstado() != null ? m.getEstado() : (m.getEstadoMovil() != null ? m.getEstadoMovil() : EstadoMovil.OPERATIVO));
        m.setEstado(estadoValor);
        m.setEstadoMovil(estadoValor);
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}