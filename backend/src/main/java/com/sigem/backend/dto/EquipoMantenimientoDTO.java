package com.sigem.backend.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record EquipoMantenimientoDTO(
        @NotNull Long equipoId,
        @NotNull LocalDate fechaRealizacion,
        Long responsableId, // obligatorio en el preventivo; en la recepción, si falta, queda el coordinador que recibe
        @Size(max = 4000) String observaciones) {
}
