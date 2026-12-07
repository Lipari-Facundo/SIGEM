package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class ReposicionEntregaItemDTO {
    @NotNull(message = "Falta el insumo de la entrega")
    private Long itemId;
    @NotNull(message = "Ingresá la cantidad")
    @PositiveOrZero(message = "La cantidad no puede ser negativa")
    @Max(value = 100000, message = "La cantidad no es válida")
    private Integer cantidad;

    public Long getItemId() { return itemId; }
    public void setItemId(Long itemId) { this.itemId = itemId; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
}