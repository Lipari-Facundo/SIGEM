package com.sigem.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pedido de baja lógica de un móvil. */
public class MovilBajaDTO {

    @NotBlank(message = "Indicá el motivo de la baja")
    @Size(max = 500, message = "El motivo de la baja no puede superar los 500 caracteres")
    private String motivo;

    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}
