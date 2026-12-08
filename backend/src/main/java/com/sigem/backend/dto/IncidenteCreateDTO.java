package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.sigem.backend.model.PrioridadIncidente;

public class IncidenteCreateDTO {

    private Long guardiaId;
    @Size(max = 255, message = "El título no puede superar 255 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "El título debe incluir letras, no solo números o símbolos")
    private String titulo;
    @Size(max = 2000, message = "La descripción no puede superar 2000 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "La descripción debe incluir letras, no solo números o símbolos")
    private String descripcion;
    @NotBlank(message = "La ubicación es obligatoria")
    @Size(max = 255, message = "La ubicación no puede superar 255 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "La ubicación debe incluir letras, no solo números o símbolos")
    private String ubicacion;
    @NotBlank(message = "El motivo es obligatorio")
    @Size(max = 255, message = "El motivo no puede superar 255 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "El motivo debe incluir letras, no solo números o símbolos")
    private String motivo;
    @Size(max = 255, message = "El nombre del paciente no puede superar 255 caracteres")
    @Pattern(regexp = PatronesValidacion.NOMBRE_PERSONA, message = "El nombre del paciente solo puede tener letras, espacios, punto, apóstrofo o guion")
    private String pacienteNombre;
    @Pattern(regexp = "^$|^\\d{7,8}$", message = "El DNI del paciente debe tener 7 u 8 números, sin puntos")
    private String pacienteDni;
    @NotNull(message = "Debes seleccionar una prioridad")
    private PrioridadIncidente prioridad;

    public Long getGuardiaId() {
        return guardiaId;
    }

    public void setGuardiaId(Long guardiaId) {
        this.guardiaId = guardiaId;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getUbicacion() {
        return ubicacion;
    }

    public void setUbicacion(String ubicacion) {
        this.ubicacion = ubicacion;
    }

    public String getMotivo() {
        return motivo;
    }

    public void setMotivo(String motivo) {
        this.motivo = motivo;
    }

    public String getPacienteNombre() {
        return pacienteNombre;
    }

    public void setPacienteNombre(String pacienteNombre) {
        this.pacienteNombre = pacienteNombre;
    }

    public String getPacienteDni() {
        return pacienteDni;
    }

    public void setPacienteDni(String pacienteDni) {
        this.pacienteDni = pacienteDni;
    }

    public PrioridadIncidente getPrioridad() {
        return prioridad;
    }

    public void setPrioridad(PrioridadIncidente prioridad) {
        this.prioridad = prioridad;
    }
}
