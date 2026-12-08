package com.sigem.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Restablecimiento con el token recibido por mail. */
public class RestablecerPasswordDTO {

    @NotBlank(message = "El enlace no es válido")
    @Size(max = 200)
    private String token;

    @NotBlank(message = "La contraseña nueva es obligatoria")
    @Size(max = 100)
    private String passwordNueva;

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public String getPasswordNueva() { return passwordNueva; }
    public void setPasswordNueva(String passwordNueva) { this.passwordNueva = passwordNueva; }
}
