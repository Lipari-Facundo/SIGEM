package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class IncidenteReasignarDTO {

    @NotNull(message = "Elegí la guardia a la que se reasigna")

    private Long guardiaId;

    public Long getGuardiaId() { return guardiaId; }
    public void setGuardiaId(Long guardiaId) { this.guardiaId = guardiaId; }
}