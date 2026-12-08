package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.sigem.backend.model.CategoriaInsumo;
import com.sigem.backend.model.TipoInsumo;

public class StockDepositoCreateDTO {
    private Long insumoId;
    @Size(max = 255, message = "El nombre no puede superar 255 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "El nombre del insumo debe incluir letras, no solo números o símbolos")
    private String nombre;
    private CategoriaInsumo categoria;
    private TipoInsumo tipo;
    @Size(max = 50, message = "La unidad de medida no puede superar 50 caracteres")
    private String unidadMedida;
    @PositiveOrZero(message = "La cantidad inicial no puede ser negativa")
    @Max(value = 100000, message = "La cantidad inicial no es válida")
    private Integer cantidadInicial;
    @PositiveOrZero(message = "El mínimo no puede ser negativo")
    @Max(value = 100000, message = "El mínimo no es válido")
    private Integer cantidadMinima;

    public Long getInsumoId() { return insumoId; }
    public void setInsumoId(Long insumoId) { this.insumoId = insumoId; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public CategoriaInsumo getCategoria() { return categoria; }
    public void setCategoria(CategoriaInsumo categoria) { this.categoria = categoria; }
    public TipoInsumo getTipo() { return tipo; }
    public void setTipo(TipoInsumo tipo) { this.tipo = tipo; }
    public String getUnidadMedida() { return unidadMedida; }
    public void setUnidadMedida(String unidadMedida) { this.unidadMedida = unidadMedida; }
    public Integer getCantidadInicial() { return cantidadInicial; }
    public void setCantidadInicial(Integer cantidadInicial) { this.cantidadInicial = cantidadInicial; }
    public Integer getCantidadMinima() { return cantidadMinima; }
    public void setCantidadMinima(Integer cantidadMinima) { this.cantidadMinima = cantidadMinima; }
}