package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Un mensaje de la conversación con el Asistente IA. De un informe anterior viaja solo su
 * especificación (métricas, filtros y período), nunca las filas.
 */
public class MensajeChatIaDTO {

    public static final String ROL_USUARIO = "usuario";
    public static final String ROL_ASISTENTE = "asistente";

    @NotBlank(message = "El rol del mensaje debe ser usuario o asistente")
    @Pattern(regexp = "usuario|asistente", message = "El rol del mensaje debe ser usuario o asistente")
    private String rol;

    @NotBlank(message = "El mensaje no puede estar vacío")
    @Size(max = 2000, message = "Cada mensaje puede tener hasta 2000 caracteres")
    private String contenido;

    @Valid
    private EspecificacionInformeDTO informe;

    public String getRol() { return rol; }
    public void setRol(String rol) { this.rol = rol; }

    public String getContenido() { return contenido; }
    public void setContenido(String contenido) { this.contenido = contenido; }

    public EspecificacionInformeDTO getInforme() { return informe; }
    public void setInforme(EspecificacionInformeDTO informe) { this.informe = informe; }
}
