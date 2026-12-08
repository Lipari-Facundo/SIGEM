package com.sigem.backend.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class InsumoNombreUpdateDTO {
    @NotBlank
    @Size(max = 255)
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "El nombre del insumo debe incluir letras, no solo números o símbolos")
    private String nombre;

    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
}
