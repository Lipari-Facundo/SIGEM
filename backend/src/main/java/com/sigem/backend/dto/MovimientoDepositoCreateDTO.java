package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.sigem.backend.model.TipoMovimientoDeposito;

public class MovimientoDepositoCreateDTO {
    @NotNull(message = "Elegí un insumo")
    private Long insumoId;
    @NotNull(message = "Elegí el tipo de movimiento")
    private TipoMovimientoDeposito tipo;
    @NotNull(message = "Ingresá la cantidad")
    @Positive(message = "La cantidad debe ser mayor a cero")
    @Max(value = 100000, message = "La cantidad no es válida")
    private Integer cantidad;
    @NotBlank(message = "El motivo es obligatorio")
    @Size(max = 500, message = "El motivo no puede superar 500 caracteres")
    private String motivo;

    public Long getInsumoId() { return insumoId; }
    public void setInsumoId(Long insumoId) { this.insumoId = insumoId; }
    public TipoMovimientoDeposito getTipo() { return tipo; }
    public void setTipo(TipoMovimientoDeposito tipo) { this.tipo = tipo; }
    public Integer getCantidad() { return cantidad; }
    public void setCantidad(Integer cantidad) { this.cantidad = cantidad; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
}