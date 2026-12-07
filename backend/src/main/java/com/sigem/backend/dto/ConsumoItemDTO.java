package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class ConsumoItemDTO {

    @NotNull(message = "Elegí un insumo")

    private Long insumoId;
    @NotNull(message = "Ingresá la cantidad")
    @Positive(message = "La cantidad debe ser mayor a cero")
    @Max(value = 1000, message = "La cantidad no es válida")
    private Integer cantidad;

    public Long getInsumoId() { return insumoId; }
    public void setInsumoId(Long insumoId) { this.insumoId = insumoId; }

    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
}