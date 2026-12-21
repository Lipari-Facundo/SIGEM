package com.sigem.backend.service;

import com.sigem.backend.dto.PanelEnfermeroDTO;
import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.Movil;
import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.GuardiaRepository;
import com.sigem.backend.repository.IncidenteRepository;
import com.sigem.backend.repository.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Panel del coordinador: quién está de guardia, en qué móvil y con qué incidentes activos. */
@Service
public class PanelEnfermerosService {

    private static final List<EstadoIncidente> INCIDENTES_ACTIVOS =
            List.of(EstadoIncidente.PENDIENTE, EstadoIncidente.EN_PROCESO);

    private final UsuarioRepository usuarioRepository;
    private final GuardiaRepository guardiaRepository;
    private final IncidenteRepository incidenteRepository;

    public PanelEnfermerosService(UsuarioRepository usuarioRepository,
                                  GuardiaRepository guardiaRepository,
                                  IncidenteRepository incidenteRepository) {
        this.usuarioRepository = usuarioRepository;
        this.guardiaRepository = guardiaRepository;
        this.incidenteRepository = incidenteRepository;
    }

    @Transactional(readOnly = true)
    public List<PanelEnfermeroDTO> listar() {
        Map<Long, Guardia> guardiaPorEnfermero = new HashMap<>();
        for (Guardia guardia : guardiaRepository.findByEstadoOrderByFechaInicioDesc(GuardiaEstado.ACTIVA)) {
            if (guardia.getEnfermero() != null) {
                // Ordenadas de la más reciente a la más vieja: queda la última.
                guardiaPorEnfermero.putIfAbsent(guardia.getEnfermero().getId(), guardia);
            }
        }
        return usuarioRepository.findByRolOrderByApellidoAscNombreAsc(Rol.ENF).stream()
                .map(enfermero -> mapear(enfermero, guardiaPorEnfermero.get(enfermero.getId())))
                .sorted(Comparator.comparing((PanelEnfermeroDTO fila) -> fila.guardia() == null)
                        .thenComparing(fila -> !fila.activo()))
                .toList();
    }

    private PanelEnfermeroDTO mapear(Usuario enfermero, Guardia guardia) {
        List<PanelEnfermeroDTO.IncidenteActivo> incidentes = incidenteRepository
                .findByAsignadoAIdAndEstadoIn(enfermero.getId(), INCIDENTES_ACTIVOS).stream()
                .map(incidente -> new PanelEnfermeroDTO.IncidenteActivo(
                        incidente.getNumeroIncidente(),
                        incidente.getPrioridad() == null ? null : incidente.getPrioridad().name(),
                        incidente.getEstado() == null ? null : incidente.getEstado().name()))
                .toList();
        PanelEnfermeroDTO.GuardiaActiva guardiaActiva = guardia == null ? null
                : new PanelEnfermeroDTO.GuardiaActiva(guardia.getId(), etiquetaMovil(guardia.getMovil()),
                        guardia.getTurno(), guardia.getFechaInicio(), guardia.getFechaFinProgramada(),
                        guardia.isTurnoExcedido());
        String nombre = ((enfermero.getNombre() == null ? "" : enfermero.getNombre()) + " "
                + (enfermero.getApellido() == null ? "" : enfermero.getApellido())).trim();
        return new PanelEnfermeroDTO(enfermero.getId(), nombre.isEmpty() ? enfermero.getUsername() : nombre,
                enfermero.getUsername(), enfermero.isActivo(), enfermero.isDisponible(), guardiaActiva, incidentes);
    }

    private static String etiquetaMovil(Movil movil) {
        if (movil == null) return null;
        String interno = movil.getNumeroInterno();
        String patente = movil.getPatente();
        String base = movil.getBaseOperativa();
        // Mismo formato que Guardias e Incidentes: "Base Central - M-01".
        if (base != null && !base.isBlank() && interno != null && !interno.isBlank()) {
            return base.trim() + " - " + interno.trim();
        }
        if (interno != null && !interno.isBlank()) {
            return "Móvil " + interno + (patente != null && !patente.isBlank() ? " · " + patente : "");
        }
        return patente != null ? patente : "Móvil #" + movil.getId();
    }
}
