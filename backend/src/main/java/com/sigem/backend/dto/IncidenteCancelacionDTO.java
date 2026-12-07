package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class IncidenteCancelacionDTO {

    @NotBlank(message = "El motivo de cancelación es obligatorio")

    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")

    private String motivo;

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}