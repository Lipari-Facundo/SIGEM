package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class CantidadMinimaDepositoDTO {
    @NotNull(message = "Ingresá el mínimo")
    @PositiveOrZero(message = "El mínimo no puede ser negativo")
    @Max(value = 100000, message = "El mínimo no es válido")
    private Integer cantidadMinima;

    public Integer getCantidadMinima() { return cantidadMinima; }
    public void setCantidadMinima(Integer cantidadMinima) { this.cantidadMinima = cantidadMinima; }
}