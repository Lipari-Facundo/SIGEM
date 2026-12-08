package com.sigem.backend.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Fila del panel del coordinador: estado actual de un enfermero. */
public record PanelEnfermeroDTO(
        Long id,
        String nombre,
        String username,
        boolean activo,
        boolean disponible,
        GuardiaActiva guardia,
        List<IncidenteActivo> incidentesActivos) {

    /** Guardia en curso del enfermero (null si no está de guardia). */
    public record GuardiaActiva(Long id, String movil, String turno, LocalDateTime inicio,
                                LocalDateTime finProgramada, boolean turnoExcedido) { }

    public record IncidenteActivo(Long numero, String prioridad, String estado) { }
}
