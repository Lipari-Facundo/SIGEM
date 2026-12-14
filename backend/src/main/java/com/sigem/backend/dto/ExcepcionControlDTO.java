package com.sigem.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Motivo por el que el enfermero no completó el control del móvil antes de atender. */
public class ExcepcionControlDTO {

    @NotBlank(message = "Indicá el motivo de la excepción")
    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "El motivo tiene que incluir letras, no solo números o símbolos")
    private String motivo;

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
