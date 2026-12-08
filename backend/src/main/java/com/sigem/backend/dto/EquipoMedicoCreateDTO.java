package com.sigem.backend.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record EquipoMedicoCreateDTO(
        @NotBlank String tipo,
        @NotBlank @Size(max = 100) @Pattern(regexp = PatronesValidacion.NUMERO_SERIE, message = PatronesValidacion.MENSAJE_NUMERO_SERIE) String numeroSerie,
        @Size(max = 255) @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "La marca debe incluir letras, no solo números o símbolos") String marca,
        @Size(max = 255) String modelo) {
}
