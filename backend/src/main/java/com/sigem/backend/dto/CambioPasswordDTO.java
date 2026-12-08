package com.sigem.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CambioPasswordDTO {

    @NotBlank(message = "Ingresá tu contraseña actual")
    private String passwordActual;

    @NotBlank(message = "Ingresá la contraseña nueva")
    @Size(max = 100, message = "La contraseña no puede superar 100 caracteres")
    private String passwordNueva;

    public String getPasswordActual() { return passwordActual; }
    public void setPasswordActual(String passwordActual) { this.passwordActual = passwordActual; }
    public String getPasswordNueva() { return passwordNueva; }
    public void setPasswordNueva(String passwordNueva) { this.passwordNueva = passwordNueva; }
}
