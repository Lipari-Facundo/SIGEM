package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.sigem.backend.model.EstadoMovil;
import com.sigem.backend.model.TipoMovil;

import java.time.LocalDate;

public class MovilDTO {

    private Long id;
    private TipoMovil tipoMovil;
    @Size(max = 100, message = "La marca no puede superar 100 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "La marca debe incluir letras, no solo números o símbolos")
    private String marca;
    @Size(max = 100, message = "El modelo no puede superar 100 caracteres")
    private String modelo;
    @Pattern(regexp = "(?i)^([A-Z]{3}\\d{3}|[A-Z]{2}\\d{3}[A-Z]{2})$", message = "La patente debe tener el formato AA123BB o ABC123")
    private String patente;
    @Min(value = 1980, message = "El año debe ser 1980 o posterior")
    @Max(value = 2100, message = "El año no es válido")
    private Integer anio;
    @Size(max = 20, message = "El número interno no puede superar 20 caracteres")
    private String numeroInterno;
    @PastOrPresent(message = "La fecha de registro no puede ser futura")
    private LocalDate fechaRegistro;
    @Size(max = 255, message = "La base operativa no puede superar 255 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "La base operativa debe incluir letras, no solo números o símbolos")
    private String baseOperativa;
    @PositiveOrZero(message = "El kilometraje no puede ser negativo")
    @Max(value = 2000000, message = "El kilometraje no es válido")
    private Integer kilometrajeActual;
    @PositiveOrZero(message = "La capacidad no puede ser negativa")
    @Max(value = 10, message = "La capacidad máxima es 10 pacientes")
    private Integer capacidadPacientes;
    @Size(max = 500, message = "Las observaciones no pueden superar 500 caracteres")
    private String observaciones;
    private EstadoMovil estadoMovil;

    // ─── Getters y Setters ────────────────────────────────────

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public TipoMovil getTipoMovil() { return tipoMovil; }
    public void setTipoMovil(TipoMovil tipoMovil) { this.tipoMovil = tipoMovil; }

    public String getMarca() { return marca; }
    public void setMarca(String marca) { this.marca = marca; }

    public String getModelo() { return modelo; }
    public void setModelo(String modelo) { this.modelo = modelo; }

    public String getPatente() { return patente; }
    public void setPatente(String patente) { this.patente = patente; }

    public Integer getAnio() { return anio; }
    public void setAnio(Integer anio) { this.anio = anio; }

    public String getNumeroInterno() { return numeroInterno; }
    public void setNumeroInterno(String numeroInterno) { this.numeroInterno = numeroInterno; }

    public LocalDate getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(LocalDate fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    public String getBaseOperativa() { return baseOperativa; }
    public void setBaseOperativa(String baseOperativa) { this.baseOperativa = baseOperativa; }

    public Integer getKilometrajeActual() { return kilometrajeActual; }
    public void setKilometrajeActual(Integer kilometrajeActual) { this.kilometrajeActual = kilometrajeActual; }

    public Integer getCapacidadPacientes() { return capacidadPacientes; }
    public void setCapacidadPacientes(Integer capacidadPacientes) { this.capacidadPacientes = capacidadPacientes; }

    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }

    public EstadoMovil getEstadoMovil() { return estadoMovil; }
    public void setEstadoMovil(EstadoMovil estadoMovil) { this.estadoMovil = estadoMovil; }
}
