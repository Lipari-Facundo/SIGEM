package com.sigem.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Pedido de recuperación: usuario o email. */
public class RecuperacionPasswordDTO {

    @NotBlank(message = "Ingresá tu usuario o email")
    @Size(max = 255)
    private String usuarioOEmail;

    public String getUsuarioOEmail() { return usuarioOEmail; }
    public void setUsuarioOEmail(String usuarioOEmail) { this.usuarioOEmail = usuarioOEmail; }
}
