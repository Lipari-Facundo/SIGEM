package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.sigem.backend.model.EstadoEquipo;

public class ControlItemInputDTO {

    private Long insumoId;
    @PositiveOrZero(message = "La cantidad contada no puede ser negativa")
    @Max(value = 10000, message = "La cantidad contada no es válida")
    private Integer cantidadContada;
    private EstadoEquipo estadoEquipo;
    @Size(max = 500, message = "La observación no puede superar 500 caracteres")
    private String observacion;
    @Size(max = 100, message = "El número de serie no puede superar 100 caracteres")
    private String numeroSerie;
    private Long asignacionEquipoId;
    private Boolean asignacionEquipoEnviada;
    private Boolean testOk;
    private Boolean equipoNoCoincide;
    @Size(max = 255, message = "El equipo observado no puede superar 255 caracteres")
    private String equipoObservado;

    public Long getInsumoId() {
        return insumoId;
    }

    public void setInsumoId(Long insumoId) {
        this.insumoId = insumoId;
    }

    public Integer getCantidadContada() {
        return cantidadContada;
    }

    public void setCantidadContada(Integer cantidadContada) {
        this.cantidadContada = cantidadContada;
    }

    public EstadoEquipo getEstadoEquipo() {
        return estadoEquipo;
    }

    public void setEstadoEquipo(EstadoEquipo estadoEquipo) {
        this.estadoEquipo = estadoEquipo;
    }

    public String getObservacion() {
        return observacion;
    }

    public void setObservacion(String observacion) {
        this.observacion = observacion;
    }

    public String getNumeroSerie() {
        return numeroSerie;
    }

    public void setNumeroSerie(String numeroSerie) {
        this.numeroSerie = numeroSerie;
    }

    public Long getAsignacionEquipoId() {
        return asignacionEquipoId;
    }

    public void setAsignacionEquipoId(Long asignacionEquipoId) {
        this.asignacionEquipoId = asignacionEquipoId;
    }

    public Boolean getAsignacionEquipoEnviada() {
        return asignacionEquipoEnviada;
    }

    public void setAsignacionEquipoEnviada(Boolean asignacionEquipoEnviada) {
        this.asignacionEquipoEnviada = asignacionEquipoEnviada;
    }

    public Boolean getTestOk() {
        return testOk;
    }

    public void setTestOk(Boolean testOk) {
        this.testOk = testOk;
    }

    public Boolean getEquipoNoCoincide() {
        return equipoNoCoincide;
    }

    public void setEquipoNoCoincide(Boolean equipoNoCoincide) {
        this.equipoNoCoincide = equipoNoCoincide;
    }

    public String getEquipoObservado() {
        return equipoObservado;
    }

    public void setEquipoObservado(String equipoObservado) {
        this.equipoObservado = equipoObservado;
    }
}
